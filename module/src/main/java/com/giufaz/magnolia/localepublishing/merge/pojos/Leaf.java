package com.giufaz.magnolia.localepublishing.merge.pojos;

import com.giufaz.magnolia.localepublishing.locale.LocaleSuffixes;

/**
 * An atomic locale-specific property or node (like {@code title_fr} or
 * {@code address_fr}) is considered a leaf: it is published only with its
 * locale. Everything inside a node leaf goes with it.
 *
 * @param name        the property or node name
 * @param locale      the locale it is published with ({@link LocaleSuffixes#localeOf})
 * @param isNode      true for a node, false for a property
 * @param fingerprint fingerprint used to compare similar objects
 */
public record Leaf(String name, String locale, boolean isNode, String fingerprint) {
}
