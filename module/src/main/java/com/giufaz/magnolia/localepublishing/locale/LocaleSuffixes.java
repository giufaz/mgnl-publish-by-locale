package com.giufaz.magnolia.localepublishing.locale;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Finds the locale of a property or node name from its suffix:
 * {@code title_fr} is {@code fr}, {@code title} the default locale.
 */
public class LocaleSuffixes {

    private final String defaultSiteLocale;
    private final List<String> siteLocales;
    private final List<String> suffixesLongestFirst;

    public LocaleSuffixes(String defaultSiteLocale, Collection<String> otherSiteLocales) {
        this.defaultSiteLocale = defaultSiteLocale;
        List<String> all = new ArrayList<>(otherSiteLocales.size() + 1);
        all.add(defaultSiteLocale);
        all.addAll(otherSiteLocales);
        this.siteLocales = List.copyOf(all);

        // de_CH must be tried before CH
        this.suffixesLongestFirst = otherSiteLocales.stream()
                .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                .toList();
    }

    /** The locale in the suffix of the name, or the default locale. */
    public String localeOf(String name) {
        return suffixOf(name).orElse(defaultSiteLocale);
    }

    /** Whether the name ends with the suffix of a site locale: {@code blocks_fr} does, {@code blocks} does not. */
    public boolean hasSuffix(String name) {
        return suffixOf(name).isPresent();
    }

    public String defaultLocale() {
        return defaultSiteLocale;
    }

    /** The site's locales, the default one first. */
    public List<String> siteLocales() {
        return siteLocales;
    }

    private Optional<String> suffixOf(String name) {
        return suffixesLongestFirst.stream()
                .filter(suffix -> name.endsWith("_" + suffix))
                .findFirst();
    }
}
