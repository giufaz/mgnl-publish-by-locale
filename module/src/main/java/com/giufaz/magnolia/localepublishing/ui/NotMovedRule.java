package com.giufaz.magnolia.localepublishing.ui;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.publication.NodeInspector;

import info.magnolia.ui.api.availability.AvailabilityDefinition;
import info.magnolia.ui.availability.rule.AbstractAvailabilityRule;
import jakarta.inject.Inject;

/** See {@link NotMovedRuleDefinition}. JCR nodes only. */
public class NotMovedRule extends AbstractAvailabilityRule<Object, NotMovedRuleDefinition> {

    private static final Logger log = LoggerFactory.getLogger(NotMovedRule.class);

    private final NodeInspector inspector;

    @Inject
    public NotMovedRule(AvailabilityDefinition availabilityDefinition, NotMovedRuleDefinition ruleDefinition,
            NodeInspector inspector) {
        super(availabilityDefinition, ruleDefinition);
        this.inspector = inspector;
    }

    @Override
    protected boolean isAvailableFor(Object item) {
        if (!(item instanceof Node node)) {
            return false;
        }
        try {
            return !inspector.inspect(node).base().moved();
        } catch (RepositoryException | RuntimeException e) {
            // not known: the engine decides at confirm
            log.debug("Cannot read the state of {}: available", node, e);
            return true;
        }
    }
}
