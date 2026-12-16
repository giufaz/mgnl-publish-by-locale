package com.giufaz.magnolia.localepublishing.locale;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javax.jcr.Node;

import info.magnolia.cms.i18n.DefaultI18nContentSupport;
import info.magnolia.cms.i18n.I18nContentSupport;
import info.magnolia.context.MgnlContext;
import info.magnolia.module.site.Site;
import info.magnolia.module.site.SiteManager;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/** The locales of a node: those of the site its mappings assign it, else the fallback site; never the request's site. */
@Singleton
public class SiteLocales {

    private final SiteManager siteManager;

    @Inject
    public SiteLocales(SiteManager siteManager) {
        this.siteManager = siteManager;
    }

    public LocaleSuffixes of(Node node) {
        I18nContentSupport i18n = i18nOf(node);
        Locale defaultLocale = i18n.getDefaultLocale();
        List<String> others = new ArrayList<>();
        if (i18n.isEnabled()) {
            for (Locale locale : i18n.getLocales()) {
                if (!locale.equals(defaultLocale)) {
                    others.add(i18n.getLanguageString(locale));
                }
            }
        }
        return new LocaleSuffixes(i18n.getLanguageString(defaultLocale), others);
    }

    /** The code of a locale in the form the node's site writes it ({@code de_CH}, or {@code de-CH}); empty if the site does not have it. */
    public Optional<String> codeOf(Node node, Locale locale) {
        I18nContentSupport i18n = i18nOf(node);
        String code = i18n.getLanguageString(locale);
        return of(node).siteLocales().contains(code) ? Optional.of(code) : Optional.empty();
    }

    private I18nContentSupport i18nOf(Node node) {
        // outside the web request: for a node no mapping covers, Multisite would answer the site of the editor's domain
        Site site = MgnlContext.doInSystemContext(() -> siteManager.getAssignedSite(node));
        if (site == null || site.getI18n() == null) {
            site = siteManager.getDefaultSite();
        }
        return site == null || site.getI18n() == null ? new DefaultI18nContentSupport() : site.getI18n();
    }
}
