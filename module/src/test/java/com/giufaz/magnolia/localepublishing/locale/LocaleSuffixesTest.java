package com.giufaz.magnolia.localepublishing.locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class LocaleSuffixesTest {

    private final LocaleSuffixes suffixes = new LocaleSuffixes("en", List.of("fr", "de", "CH", "de_CH"));

    @Test
    void test_localeOf_nameWithALocaleSuffix() {
        assertEquals("fr", suffixes.localeOf("title_fr"));
        assertEquals("de", suffixes.localeOf("title_de"));
    }

    @Test
    void test_localeOf_longestSuffixWins() {
        assertEquals("de_CH", suffixes.localeOf("title_de_CH"));
    }

    @Test
    void test_localeOf_nameWithoutASuffixOfTheSite() {
        assertEquals("en", suffixes.localeOf("title"));
        assertEquals("en", suffixes.localeOf("type_xx"));
    }

    @Test
    void test_localeOf_defaultLocaleIsNotASuffix() {
        // Magnolia stores the default locale's values without a suffix: title_en is one more plain name
        assertEquals("en", suffixes.localeOf("title_en"));
    }

    @Test
    void test_localeOf_siteWithHyphenatedLocales() {
        LocaleSuffixes ietf = new LocaleSuffixes("en", List.of("de", "de-CH"));
        assertEquals("de-CH", ietf.localeOf("title_de-CH"));
        assertEquals("en", ietf.localeOf("title_de_CH"));
    }

    @Test
    void test_hasSuffix_onlyTheSuffixOfAnotherSiteLocale() {
        assertTrue(suffixes.hasSuffix("blocks_fr"));
        assertTrue(suffixes.hasSuffix("address_de_CH"));
        assertFalse(suffixes.hasSuffix("blocks"));
        assertFalse(suffixes.hasSuffix("blocks_en"));
        assertFalse(suffixes.hasSuffix("type_xx"));
    }

    @Test
    void test_siteLocales_defaultFirstThenTheSiteOrder() {
        assertEquals(List.of("en", "fr", "de", "CH", "de_CH"), suffixes.siteLocales());
    }
}
