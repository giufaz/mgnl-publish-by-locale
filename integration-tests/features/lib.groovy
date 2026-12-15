// Test driver library, prepended to every script the features post to /.rest/pbl-demo/groovy (author or public).
// A feature step calls one function; its result is printed as JSON (driver.feature).
import info.magnolia.context.MgnlContext
import info.magnolia.module.ModuleRegistry
import info.magnolia.objectfactory.Components
import com.fasterxml.jackson.databind.ObjectMapper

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
