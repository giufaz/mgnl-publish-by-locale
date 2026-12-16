package com.giufaz.magnolia.localepublishing.ui;

import info.magnolia.ui.api.availability.AvailabilityRuleType;
import info.magnolia.ui.api.availability.ConfiguredAvailabilityRuleDefinition;

/**
 * Availability: the node's site has two locales or more, and the node is not of an excluded type.
 * Also {@code $type: publishByLocaleSiteLanguagesRule}.
 */
@AvailabilityRuleType(SiteLanguagesRuleDefinition.TYPE)
public class SiteLanguagesRuleDefinition extends ConfiguredAvailabilityRuleDefinition {

    public static final String TYPE = "publishByLocaleSiteLanguagesRule";

    public SiteLanguagesRuleDefinition() {
        setImplementationClass(SiteLanguagesRule.class);
    }
}
