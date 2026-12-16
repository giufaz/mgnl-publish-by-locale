package com.giufaz.magnolia.localepublishing.ui;

import info.magnolia.ui.api.availability.AvailabilityRuleType;
import info.magnolia.ui.api.availability.ConfiguredAvailabilityRuleDefinition;

/**
 * Availability of the commit of "Unpublish by locale": the node was not moved or renamed since it was published.
 * Also {@code $type: publishByLocaleNotMovedRule}.
 */
@AvailabilityRuleType(NotMovedRuleDefinition.TYPE)
public class NotMovedRuleDefinition extends ConfiguredAvailabilityRuleDefinition {

    public static final String TYPE = "publishByLocaleNotMovedRule";

    public NotMovedRuleDefinition() {
        setImplementationClass(NotMovedRule.class);
    }
}
