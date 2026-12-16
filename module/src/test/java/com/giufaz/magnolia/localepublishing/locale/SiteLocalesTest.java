package com.giufaz.magnolia.localepublishing.locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javax.jcr.Node;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import info.magnolia.cms.i18n.DefaultI18nContentSupport;
import info.magnolia.cms.i18n.LocaleDefinition;
import info.magnolia.context.MgnlContext;
import info.magnolia.context.SystemContext;
import info.magnolia.test.mock.MockContext;
import info.magnolia.test.mock.MockWebContext;
import info.magnolia.module.site.Site;
import info.magnolia.module.site.SiteManager;
import info.magnolia.test.ComponentsTestUtil;

class SiteLocalesTest {

    private final SiteManager siteManager = mock(SiteManager.class);
    private final SiteLocales siteLocales = new SiteLocales(siteManager);
    private final Node node = mock(Node.class);

    @BeforeEach
    void editorRequest() {
        ComponentsTestUtil.setInstance(SystemContext.class, new MockContext());
        MgnlContext.setInstance(new MockWebContext());
    }

    @AfterEach
    void cleanUp() {
        MgnlContext.setInstance(null);
        ComponentsTestUtil.clear();
    }

    private static Site site(boolean enabled, String defaultLocale, String... others) {
        DefaultI18nContentSupport i18n = new DefaultI18nContentSupport();
        i18n.setEnabled(enabled);
        i18n.setFallbackLocale(Locale.forLanguageTag(defaultLocale));
        i18n.addLocale(LocaleDefinition.make(defaultLocale, null, true));
        for (String other : others) {
            String[] parts = other.split("_");
            i18n.addLocale(LocaleDefinition.make(parts[0], parts.length > 1 ? parts[1] : null, true));
        }
        Site site = mock(Site.class);
        when(site.getI18n()).thenReturn(i18n);
        return site;
    }

    @Test
    void test_of_localesOfTheAssignedSite() {
        Site site = site(true, "en", "fr", "de", "de_CH");
        when(siteManager.getAssignedSite(any(Node.class))).thenReturn(site);
        assertEquals(List.of("en", "fr", "de", "de_CH"), siteLocales.of(node).siteLocales());
        assertEquals("de_CH", siteLocales.of(node).localeOf("title_de_CH"));
    }

    @Test
    void test_of_siteIsAskedOutsideTheRequest() {
        Site site = site(true, "en", "fr");
        when(siteManager.getAssignedSite(any(Node.class))).thenAnswer(call -> {
            assertFalse(MgnlContext.isWebContext());
            return site;
        });
        assertEquals(List.of("en", "fr"), siteLocales.of(node).siteLocales());
    }

    @Test
    void test_of_i18nDisabled_onlyTheDefaultLocale() {
        Site site = site(false, "en", "fr");
        when(siteManager.getAssignedSite(any(Node.class))).thenReturn(site);
        assertEquals(List.of("en"), siteLocales.of(node).siteLocales());
    }

    @Test
    void test_codeOf_inTheSiteForm_emptyIfTheSiteDoesNotHaveIt() {
        Site site = site(true, "en", "fr", "de_CH");
        when(siteManager.getAssignedSite(any(Node.class))).thenReturn(site);
        assertEquals(Optional.of("de_CH"), siteLocales.codeOf(node, Locale.forLanguageTag("de-CH")));
        assertEquals(Optional.of("en"), siteLocales.codeOf(node, Locale.ENGLISH));
        assertEquals(Optional.empty(), siteLocales.codeOf(node, Locale.ITALIAN));
    }

    @Test
    void test_of_noAssignedSite_theDefaultSite() {
        Site fallback = site(true, "it", "en");
        when(siteManager.getDefaultSite()).thenReturn(fallback);
        assertEquals(List.of("it", "en"), siteLocales.of(node).siteLocales());
    }
}
