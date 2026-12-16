// Test driver library, prepended to every script the features post to /.rest/pbl-demo/groovy (author or public).
// A feature step calls one function; its result is printed as JSON (driver.feature).
import javax.jcr.Node
import javax.jcr.PropertyType
import info.magnolia.cms.core.version.VersionManager
import info.magnolia.commands.CommandsManager
import info.magnolia.config.converters.RawDefinitionViewToMapConverter
import info.magnolia.config.registry.Registry
import info.magnolia.config.source.raw.DefinitionRawViewMapWrapper
import info.magnolia.context.MgnlContext
import info.magnolia.context.SystemContext
import info.magnolia.init.MagnoliaConfigurationProperties
import info.magnolia.jcr.util.NodeTypes
import info.magnolia.module.ModuleRegistry
import info.magnolia.objectfactory.Components
import info.magnolia.ui.api.app.registry.AppDescriptorRegistry
import info.magnolia.ui.contentapp.configuration.BrowserDescriptor
import com.fasterxml.jackson.databind.ObjectMapper
import com.giufaz.magnolia.localepublishing.ModuleProperties
import com.giufaz.magnolia.localepublishing.PublishByLocaleException
import com.giufaz.magnolia.localepublishing.column.LocaleColumnService
import com.giufaz.magnolia.localepublishing.ui.LocaleStatusColumnDefinition
import com.giufaz.magnolia.localepublishing.ui.activation.AppActivation
import com.giufaz.magnolia.localepublishing.jcr.PublicationStampReader
import com.giufaz.magnolia.localepublishing.jcr.BranchReader
import com.giufaz.magnolia.localepublishing.jcr.version.MergedVersionWriter
import com.giufaz.magnolia.localepublishing.jcr.PublicationScope
import com.giufaz.magnolia.localepublishing.locale.SiteLocales
import com.giufaz.magnolia.localepublishing.merge.NodeMergerByLocale
import com.giufaz.magnolia.localepublishing.publication.NodePublisherByLocale
import com.giufaz.magnolia.localepublishing.publication.NodeStatusService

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

// A folder, published
def folder(String ws, String path) {
    create(ws, path, [type: 'mgnl:folder'])
    stockPublish(ws, path)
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

def remove(String ws, String path) {
    def session = jcr(ws)
    session.getNode(path).remove()
    session.save()
    path
}

def move(String ws, String path, String newPath) {
    def session = jcr(ws)
    session.move(path, newPath)
    session.save()
    newPath
}

// A strong reference (REFERENCE property) from a node to another one
def reference(String ws, String path, String property, String targetPath) {
    def session = jcr(ws)
    session.getNode(path).setProperty(property, session.getNode(targetPath))
    session.save()
    path
}

def addMixin(String ws, String path, String mixin) {
    def node = jcr(ws).getNode(path)
    node.addMixin(mixin)
    node.session.save()
    [mixins: node.mixinNodeTypes*.name]
}

// First among its siblings: the rows at the top of a tree are on screen in the browser
def toTop(String ws, String path) {
    def node = jcr(ws).getNode(path)
    def first = node.parent.nodes.find { !it.name.startsWith('jcr:') && !it.name.startsWith('rep:') }
    if (first.name != node.name) {
        node.parent.orderBefore(node.name, first.name)
        node.session.save()
    }
    [path: path]
}

// ---- reading and merging (the module)

def siteLocales(String ws, String path) { Components.newInstance(SiteLocales).of(jcr(ws).getNode(path)).siteLocales() }

def reader(Node node) { new BranchReader(Components.newInstance(SiteLocales).of(node)) }

def branch(String ws, String path) {
    def node = jcr(ws).getNode(path)
    reader(node).read(node)
}

def addVersion(String ws, String path) { [name: Components.getComponent(VersionManager).addVersion(jcr(ws).getNode(path)).name] }

def frozen(Node node, String version) { Components.getComponent(VersionManager).getVersion(node, version).unwrap().frozenNode }

def versionBranch(String ws, String path, String version) {
    def node = jcr(ws).getNode(path)
    reader(node).read(frozen(node, version))
}

def versionNames(String ws, String path) {
    Components.getComponent(VersionManager).getAllVersions(jcr(ws).getNode(path)).collect { it.name }.findAll { it != 'jcr:rootVersion' }
}

// Children of the node, or of one of its versions, that are published with it, in their order
def childNames(String ws, String path, String version = null) {
    def node = jcr(ws).getNode(path)
    PublicationScope.children(version ? frozen(node, version) : node).collect { it.name }
}

def versionState(String ws, String path, String version) {
    def frozen = frozen(jcr(ws).getNode(path), version)
    [state: frozen.hasProperty(ModuleProperties.STATE) ? frozen.getProperty(ModuleProperties.STATE).string : null]
}

def inVersionStore(String ws, String path) {
    def id = jcr(ws).getNode(path).identifier
    try { Components.getComponent(SystemContext).getJCRSession('magnolia-mgnlVersion').getNodeByIdentifier(id); [found: true] }
    catch (javax.jcr.ItemNotFoundException e) { [found: false] }
}

// Writes the version that publishing these locales would publish (no published version: a first publication);
// returns its name and the merge it was written from
def writeMerged(String ws, String path, String publishedVersion, List locales) {
    def node = Components.getComponent(SystemContext).getJCRSession(ws).getNode(path)
    def published = publishedVersion ? frozen(node, publishedVersion) : null
    def merged = new NodeMergerByLocale().merge(reader(node).read(node), published == null ? null : reader(node).read(published), locales as Set)
    def request = new MergedVersionWriter.Request(node, merged, node, published, 'superuser', 'by locale ' + locales, '{"test":1}')
    [name: Components.newInstance(MergedVersionWriter).write(request), merged: merged.toBranchNode()]
}

// Writes a published version again, nothing taken from the author (as an unpublication by locale does)
def writeAgain(String ws, String path, String publishedVersion) {
    def node = Components.getComponent(SystemContext).getJCRSession(ws).getNode(path)
    def published = frozen(node, publishedVersion)
    def branch = reader(node).read(published)
    def merged = new NodeMergerByLocale().merge(branch, branch, [] as Set)
    def request = new MergedVersionWriter.Request(node, merged, published, published, 'superuser', 'again', '{"test":2}')
    [name: Components.newInstance(MergedVersionWriter).write(request), merged: merged.toBranchNode()]
}




// ---- Magnolia's own actions

def command(String catalog, String name, String ws, String path, Map extra = [:]) {
    def node = jcr(ws).getNode(path)
    Components.getComponent(CommandsManager).executeCommand(catalog, name, [repository: ws, path: path, uuid: node.identifier] + extra)
    path
}

// Publish of both apps: a new version, published
def stockPublish(String ws, String path) { command('versioned', 'publish', ws, path) }
// "Publish incl. subpages" of the Pages app: no version
def stockPublishUnversioned(String ws, String path) { command('default', 'publish', ws, path, [recursive: 'true']) }
def stockUnpublish(String ws, String path) { command('default', 'unpublish', ws, path) }

def rename(String ws, String path, String newName) {
    def session = jcr(ws)
    def newPath = path.substring(0, path.lastIndexOf('/') + 1) + newName
    session.move(path, newPath)
    session.save()
    [path: newPath]
}

// As a new live copy: the publication data and the stamp of another node, without its status
def copyPublicationData(String ws, String fromPath, String toPath) {
    def session = jcr(ws)
    def from = session.getNode(fromPath)
    def to = session.getNode(toPath)
    ['mgnl:lastActivated', 'mgnl:lastActivatedBy', 'mgnl:lastActivatedVersion', ModuleProperties.STATE].each {
        if (from.hasProperty(it)) to.setProperty(it, from.getProperty(it).value)
    }
    session.save()
    toPath
}

// ---- status of a node (the dialogs and the column)

def status(String ws, String path) { Components.newInstance(NodeStatusService).status(jcr(ws).getNode(path)) }

// ---- publication by locale (the engine)

def locales(List codes) { codes.collect { Locale.forLanguageTag(it.replace('_', '-')) } }

// a refusal as [refused: message]; anything else fails the step
def guarded(Closure action) {
    try { action() } catch (PublishByLocaleException e) { [refused: e.message] }
}

def publishByLocale(String ws, String path, List codes) {
    guarded { Components.getComponent(NodePublisherByLocale).publish(ws, path, locales(codes), 'it') }
}

def unpublishByLocale(String ws, String path, List codes) {
    guarded { Components.getComponent(NodePublisherByLocale).unpublish(ws, path, locales(codes), 'it') }
}

// Two publications by locale of the same node at the same moment, from two threads
def parallel(String ws, String path, List a, List b) {
    def system = Components.getComponent(SystemContext)
    def results = Collections.synchronizedList([])
    def threads = [a, b].collect { codes ->
        Thread.start {
            MgnlContext.setInstance(system)
            try { results << plain(publishByLocale(ws, path, codes)) } catch (e) { results << [error: e.toString()] }
            finally { system.release(); MgnlContext.setInstance(null) }
        }
    }
    threads*.join()
    results
}

// What a node holds: its own values, its children, and the locales its valid stamp hides (on the public: what the
// Delivery filter will hide)
def content(String ws, String path) {
    def session = jcr(ws)
    session.refresh(false)
    if (!session.nodeExists(path)) {
        return [exists: false]
    }
    def node = session.getNode(path)
    def values = node.properties.findAll { !it.name.startsWith('jcr:') && !it.name.startsWith('mgnl:') }.collectEntries {
        [(it.name): it.isMultiple() ? it.values*.string : it.type == PropertyType.BINARY ? 'binary' : it.string]
    }
    [exists: true, values: values, children: node.nodes.collect { it.name }.findAll { !it.startsWith('jcr:') },
     notPublished: Components.newInstance(PublicationStampReader).notPublishedOn(node),
     green: NodeTypes.Activatable.getActivationStatus(node) == NodeTypes.Activatable.ACTIVATION_STATUS_ACTIVATED,
     lastModified: node.hasProperty('mgnl:lastModified') ? node.getProperty('mgnl:lastModified').string : null]
}

// ---- light modules on the instance: Magnolia picks a change up within seconds

def lightDir() { new File(Components.getComponent(MagnoliaConfigurationProperties).getProperty('magnolia.resources.dir')) }

// The text comes in base64: YAML has "$type", which Groovy would read in the script as a variable
def lightWrite(String path, String base64) {
    def file = new File(lightDir(), path)
    file.parentFile.mkdirs()
    file.bytes = base64.decodeBase64()
    [written: path]
}

def lightDelete(String path) {
    def file = new File(lightDir(), path)
    [deleted: file.isDirectory() ? file.deleteDir() : file.delete()]
}

// ---- module config and apps

def moduleConfig() {
    def module = Components.getComponent(ModuleRegistry).getModuleInstance('publish-by-locale')
    [excludedNodeTypes: module.excludedNodeTypes as List, maxIdleDays: module.stateCache.maxIdleDays]
}

// Applies these apps (name: node types) as a config change does; [:] = an empty config. restoreApps() applies the
// module config again. A light module can't empty the config: the demo's decoration comes after it
def applyApps(Map apps) {
    Components.getComponent(AppActivation).apply(apps.collectEntries { name, nodeTypes ->
        def app = new com.giufaz.magnolia.localepublishing.config.PublishByLocaleAppConfig()
        app.nodeTypes = nodeTypes as List
        [name, app]
    })
    [applying: apps.keySet() as List]
}

def restoreApps() {
    Components.getComponent(AppActivation).apply(Components.getComponent(ModuleRegistry).getModuleInstance('publish-by-locale').apps)
    [applying: 'module config']
}

// The module's view: the apps applied, the decorators in the app registry's chain (all, and its own), the decorations done
def activation() { Components.getComponent(AppActivation).diagnostics() }

def appRegistry() { Components.getComponent(AppDescriptorRegistry) }

// [name, value] of the entries of a map, or of the named entries of a list (YAML "- name: x")
def namedItems(c) {
    c instanceof Map ? c.collect { k, v -> [k.toString(), v] }
        : c instanceof List ? c.findAll { it instanceof Map && it.name != null }.collect { [it.name.toString(), it] } : []
}

// An app as the registry serves it. From the raw definition (a duplicate in a list shows there), per browser sub-app: the
// action names, the buttons per section and group, the two definitions of the module and how often they and their buttons
// occur. From the bean: the buttons, and the class, node types and rules of "Publish by locale". The decorators of the app
def appState(String name) {
    def provider
    try { provider = appRegistry().getProvider(name) } catch (Registry.NoSuchDefinitionException e) { return [exists: false] }
    def result = [exists: true, valid: provider.valid, decorators: provider.decorators.collect { it.toString() },
                  lastModified: provider.lastModified]
    if (!provider.valid) return result
    def raw = provider.raw instanceof DefinitionRawViewMapWrapper ? provider.raw.rawMap : RawDefinitionViewToMapConverter.rawViewToMap(provider.raw)
    result.subApps = [:]
    namedItems(raw.subApps).each { subName, sub ->
        if (!(sub instanceof Map) || !(sub.workbench instanceof Map)) return
        def actions = namedItems(sub.actions)
        def sections = namedItems(sub.actionbar instanceof Map ? sub.actionbar.sections : null).collectEntries { sectionName, section ->
            [sectionName, namedItems(section instanceof Map ? section.groups : null).collectEntries { groupName, group ->
                [groupName, namedItems(group instanceof Map ? group.items : null).collect { it[0] }] }]
        }
        def buttons = sections.values().collect { it.values() }.flatten()
        result.subApps[subName] = [actions: actions.collect { it[0] }, sections: sections,
                                   publishByLocale: actions.find { it[0] == 'publishByLocale' }?.getAt(1),
                                   unpublishByLocale: actions.find { it[0] == 'unpublishByLocale' }?.getAt(1),
                                   publishActions: actions.count { it[0] == 'publishByLocale' }, unpublishActions: actions.count { it[0] == 'unpublishByLocale' },
                                   publishButtons: buttons.count { it == 'publishByLocale' }, unpublishButtons: buttons.count { it == 'unpublishByLocale' }]
    }
    def descriptor = provider.get()
    result.label = descriptor.label
    result.bean = descriptor.subApps.findAll { k, v -> v instanceof BrowserDescriptor }.collectEntries { subName, sub ->
        def publish = sub.actions.get('publishByLocale')
        [subName, [sections: sub.actionbar == null ? [:] : sub.actionbar.sections.collectEntries { s -> [s.name, s.groups.collectEntries { g -> [g.name, g.items*.name] }] },
                   publishClass: publish?.class?.name, publishNodeTypes: publish?.availability?.nodeTypes as List,
                   publishRules: publish?.availability?.rules?.collect { it.class.simpleName.replaceAll(/\$.*/, '') }]]
    }
    result
}

// The registered apps that have one of the two actions in a browser sub-app
def appsWithActions() {
    appRegistry().allProviders.findAll { provider ->
        provider.valid && provider.get().subApps.values().any { sub ->
            sub instanceof BrowserDescriptor && sub.actions.any { k, v -> k in ['publishByLocale', 'unpublishByLocale'] || v.class.name.contains('localepublishing') }
        }
    }.collect { it.metadata.name }.sort()
}

// n lookups of an app (and every tenth time of all the apps): the decorations they cost, and how many different raw
// definitions and modification dates were served
def lookups(String name, int n) {
    def before = activation().decorations
    def raws = [] as Set
    def modified = [] as Set
    n.times { i ->
        def provider = appRegistry().getProvider(name)
        provider.get()
        raws << System.identityHashCode(provider.raw)
        modified << provider.lastModified
        if (i % 10 == 0) appRegistry().allProviders.each { if (it.valid) it.get() }
    }
    [decorations: activation().decorations - before, rawInstances: raws.size(), lastModifiedValues: modified.size()]
}

// The columns of an app's browser views as the registry serves them: per view the names in order, and the module's
// column (bean), whatever its name
def appColumns(String name) {
    appRegistry().getProvider(name).get().subApps.findAll { k, v -> v instanceof BrowserDescriptor }.collectEntries { subName, sub ->
        [subName, sub.workbench.contentViews.collectEntries { view ->
            def columns = view.hasProperty('columns') ? view.columns : []
            def ours = columns.find { it instanceof LocaleStatusColumnDefinition }
            [view.name, [columns: columns*.name, ours: ours == null ? null
                    : [name: ours.name, label: ours.label, width: ours.width, sortable: ours.sortable, nodeTypes: ours.nodeTypes]]]
        }]
    }
}

// ---- the column "Language status"

def columnService() { Components.getComponent(LocaleColumnService) }

// The cache entries; clear = true empties it first
def columnCache(boolean clear = false) {
    if (clear) columnService().clearCache()
    [size: columnService().cacheSize()]
}

// What the column must never change on a node: its publication data, its modification date, its stamp, its versions
def columnFacts(Node node) {
    def values = ['mgnl:lastModified', 'mgnl:lastActivated', 'mgnl:lastActivatedBy', 'mgnl:lastActivatedVersion',
                  'mgnl:activationStatus', ModuleProperties.STATE].collectEntries { [(it): node.hasProperty(it) ? node.getProperty(it).string : null] }
    def versions = Components.getComponent(VersionManager).getAllVersions(node)
    values + [versions: versions == null ? [] : versions.collect { it.name }.findAll { it != 'jcr:rootVersion' }]
}

// A row of the column in an app configured for these node types: [applies: false] for an empty cell, else the statuses
// with their order and where they came from (CACHE, STAMP, NEVER_PUBLISHED, EXACT_CHECK), and the statuses of
// the exact check to compare. untouched: the read wrote nothing on the node
def columnRead(String ws, String path, List nodeTypes) {
    def session = jcr(ws)
    session.refresh(false)
    def node = session.getNode(path)
    def before = columnFacts(node)
    def reading = columnService().read(node, nodeTypes)
    def result = reading.isPresent()
        ? [applies: true, source: reading.get().source(), statuses: reading.get().states(), order: reading.get().states().keySet() as List]
        : [applies: false]
    result.untouched = columnFacts(node) == before
    if (reading.isPresent()) result.exact = status(ws, path).statuses()
    result
}
