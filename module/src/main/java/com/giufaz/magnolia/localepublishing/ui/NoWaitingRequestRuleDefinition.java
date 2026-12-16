package com.giufaz.magnolia.localepublishing.ui;

import info.magnolia.ui.api.availability.AvailabilityRuleType;
import info.magnolia.ui.api.availability.ConfiguredAvailabilityRuleDefinition;

/**
 * Availability of the commit of the two dialogs: no request waits for approval on the node.
 * Also {@code $type: publishByLocaleNoWaitingRequestRule}.
 */
@AvailabilityRuleType(NoWaitingRequestRuleDefinition.TYPE)
public class NoWaitingRequestRuleDefinition extends ConfiguredAvailabilityRuleDefinition {

    public static final String TYPE = "publishByLocaleNoWaitingRequestRule";

    public NoWaitingRequestRuleDefinition() {
        setImplementationClass(NoWaitingRequestRule.class);
    }
}
