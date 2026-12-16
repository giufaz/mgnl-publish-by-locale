package com.giufaz.magnolia.localepublishing.jcr;

import java.util.Set;

import com.giufaz.magnolia.localepublishing.ModuleProperties;

/**
 * How each property is treated: never copied (the repository's and the module's), system (structure, {@code mgnl:*})
 * or leaf (content of a locale). Volatile system properties (dates, users, publication data) are never compared.
 */
public final class PropertyKinds {

    private static final Set<String> REPOSITORY = Set.of(
            "jcr:primaryType", "jcr:mixinTypes", "jcr:uuid",
            "jcr:frozenPrimaryType", "jcr:frozenMixinTypes", "jcr:frozenUuid",
            "jcr:baseVersion", "jcr:versionHistory", "jcr:predecessors", "jcr:successors", "jcr:isCheckedOut",
            "jcr:mergeFailed", "jcr:activity", "jcr:configuration", "jcr:lockOwner", "jcr:lockIsDeep",
            "jcr:created", "jcr:createdBy");

    private static final Set<String> VOLATILE = Set.of(
            "mgnl:lastModified", "mgnl:lastModifiedBy", "mgnl:created", "mgnl:createdBy",
            "mgnl:lastActivated", "mgnl:lastActivatedBy", "mgnl:lastActivatedVersion", "mgnl:lastActivatedVersionCreated",
            "mgnl:activationStatus", "mgnl:comment",
            "jcr:lastModified", "jcr:lastModifiedBy");

    private PropertyKinds() {
    }

    public static boolean isNeverCopied(String name) {
        return REPOSITORY.contains(name) || ModuleProperties.STATE.equals(name);
    }

    public static boolean isSystem(String name) {
        return !isNeverCopied(name) && (name.startsWith("mgnl:") || VOLATILE.contains(name));
    }

    public static boolean isLeaf(String name) {
        return !isNeverCopied(name) && !isSystem(name);
    }

    /** Whether the property takes part in fingerprints. */
    public static boolean counts(String name) {
        return !isNeverCopied(name) && !VOLATILE.contains(name);
    }
}
