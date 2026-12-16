// Test driver library, prepended to every script the features post to /.rest/pbl-demo/groovy (author or public).
// A feature step calls one function; its result is printed as JSON (driver.feature).
import javax.jcr.Node
import info.magnolia.cms.core.version.VersionManager
import info.magnolia.context.MgnlContext
import info.magnolia.jcr.util.NodeTypes
import info.magnolia.module.ModuleRegistry
import info.magnolia.objectfactory.Components
import com.fasterxml.jackson.databind.ObjectMapper
import com.giufaz.magnolia.localepublishing.jcr.BranchReader
import com.giufaz.magnolia.localepublishing.locale.SiteLocales
import com.giufaz.magnolia.localepublishing.merge.NodeMergerByLocale

def jcr(String ws) { MgnlContext.getJCRSession(ws) }

// Records and enums as plain maps and strings, for JSON
def plain(x) {
    if (x == null) return null
    if (x instanceof GString) return x.toString()
    if (x instanceof Enum) return x.name()
    if (x instanceof Map) return x.collectEntries { k, v -> [(k.toString()): plain(v)] }
    if (x instanceof Collection) return x.collect { plain(it) }
    if (x.class.isRecord()) return x.class.recordComponents.collectEntries { [(it.name): plain(it.accessor.invoke(x))] }
    x
}

def toJson(x) { new ObjectMapper().writeValueAsString(plain(x)) }

// Installed version of each module, null when it is not installed
def moduleVersions(List names) {
    def registry = Components.getComponent(ModuleRegistry)
    names.collectEntries { [(it): registry.isModuleRegistered(it) ? registry.getDefinition(it).version.toString() : null] }
}

// ---- content

// spec: [type: 'mgnl:page', props: [title: 'T', title_fr: 'T fr'], children: [main: [type: 'mgnl:area', children: [...]]]]
// a List value becomes a multi-value property, a byte[] a binary
def build(Node parent, String name, Map spec) {
    def node = parent.addNode(name, spec.type ?: 'mgnl:contentNode')
    (spec.props ?: [:]).each { k, v -> setProp(node, k, v) }
    (spec.children ?: [:]).each { k, v -> build(node, k, v) }
    node
}

def setProp(Node node, String name, value) {
    if (value instanceof List) {
        node.setProperty(name, value.collect { it.toString() } as String[])
    } else if (value instanceof byte[]) {
        node.setProperty(name, node.session.valueFactory.createBinary(new ByteArrayInputStream(value)))
    } else {
        node.setProperty(name, value.toString())
    }
}

def create(String ws, String path, Map spec) {
    def session = jcr(ws)
    build(session.getNode(path.substring(0, path.lastIndexOf('/')) ?: '/'), path.substring(path.lastIndexOf('/') + 1), spec)
    session.save()
    path
}

// As a dialog save: the values, then the modification date
def edit(String ws, String path, Map props) {
    def node = jcr(ws).getNode(path)
    props.each { k, v -> setProp(node, k, v) }
    if (!node.isNodeType(NodeTypes.Resource.NAME)) {
        NodeTypes.LastModified.update(node)
    }
    node.session.save()
    path
}

// A page of the demo: texts in three locales, an area with two blocks, a French address, a binary, a sub-page
def samplePage() {
    [type: 'mgnl:page', props: ['mgnl:template': 'publish-by-locale-demo:pages/basic', title: 'T', title_fr: 'T fr', title_de: 'T de'],
     children: [
         main: [type: 'mgnl:area', children: [
             '0': [type: 'mgnl:component', props: ['mgnl:template': 'publish-by-locale-demo:components/text',
                     headline: 'H0', headline_fr: 'H0 fr', headline_de: 'H0 de']],
             '1': [type: 'mgnl:component', props: ['mgnl:template': 'publish-by-locale-demo:components/text',
                     headline: 'H1', headline_fr: 'H1 fr']]]],
         address_fr: [type: 'mgnl:contentNode', props: [street: 'rue', city: 'Paris']],
         photo: [type: 'mgnl:resource', props: ['jcr:data': 'p1'.bytes, 'jcr:mimeType': 'image/jpeg']],
         'sub-page': [type: 'mgnl:page', props: ['mgnl:template': 'publish-by-locale-demo:pages/basic', title: 'Sub']]]]
}

// An item of the demo app: every site locale, a shared multi-value, a multifield entry with a translated label, a binary
def sampleItem() {
    [type: 'pbld:item', props: [title: 'T', title_fr: 'T fr', title_de: 'T de', title_de_CH: 'T ch', title_it: 'T it', tags: ['a', 'b']],
     children: [
         links: [type: 'mgnl:contentNode', children: [
             links0: [type: 'mgnl:contentNode', props: [url: 'u0', label: 'L0', label_fr: 'L0 fr']]]],
         file: [type: 'mgnl:resource', props: ['jcr:data': 'v1'.bytes, 'jcr:mimeType': 'text/plain']]]]
}

// ---- reading and merging (the module)

def siteLocales(String ws, String path) { Components.newInstance(SiteLocales).of(jcr(ws).getNode(path)).siteLocales() }

def reader(Node node) { new BranchReader(Components.newInstance(SiteLocales).of(node)) }

def branch(String ws, String path) {
    def node = jcr(ws).getNode(path)
    reader(node).read(node)
}

def addVersion(String ws, String path) { [name: Components.getComponent(VersionManager).addVersion(jcr(ws).getNode(path)).name] }

def versionBranch(String ws, String path, String version) {
    def node = jcr(ws).getNode(path)
    reader(node).read(Components.getComponent(VersionManager).getVersion(node, version).unwrap().frozenNode)
}

// The locales that publishing alone would change nothing, the version standing for what is online
def upToDate(String ws, String path, String version) {
    new NodeMergerByLocale().upToDateLocales(branch(ws, path), versionBranch(ws, path, version), siteLocales(ws, path))
}
