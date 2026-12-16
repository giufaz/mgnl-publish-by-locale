package com.giufaz.magnolia.localepublishing.ui;

import javax.jcr.Node;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.config.ExcludedNodeTypes;
import com.giufaz.magnolia.localepublishing.locale.SiteLocales;

import info.magnolia.ui.api.availability.AvailabilityDefinition;
import info.magnolia.ui.availability.rule.AbstractAvailabilityRule;
import jakarta.inject.Inject;

/** See {@link SiteLanguagesRuleDefinition}. JCR nodes only. */
public class SiteLanguagesRule extends AbstractAvailabilityRule<Object, SiteLanguagesRuleDefinition> {

    private static final Logger log = LoggerFactory.getLogger(SiteLanguagesRule.class);

    private final SiteLocales siteLocales;
    private final ExcludedNodeTypes excluded;

    @Inject
    public SiteLanguagesRule(AvailabilityDefinition availabilityDefinition, SiteLanguagesRuleDefinition ruleDefinition,
            SiteLocales siteLocales, ExcludedNodeTypes excluded) {
        super(availabilityDefinition, ruleDefinition);
        this.siteLocales = siteLocales;
        this.excluded = excluded;
    }

    @Override
    protected boolean isAvailableFor(Object item) {
        if (!(item instanceof Node node)) {
            return false;
        }
        try {
            return excluded.of(node) == null && siteLocales.of(node).siteLocales().size() > 1;
        } catch (RuntimeException e) {
            log.debug("Cannot read the languages of the site of {}: not available", node, e);
            return false;
        }
    }
}
