package com.giufaz.magnolia.localepublishing.ui;

import javax.jcr.Node;
import javax.jcr.RepositoryException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.publication.NodePublisherByLocale;

import info.magnolia.ui.api.availability.AvailabilityDefinition;
import info.magnolia.ui.availability.rule.AbstractAvailabilityRule;
import jakarta.inject.Inject;

/** See {@link NoWaitingRequestRuleDefinition}. JCR nodes only. */
public class NoWaitingRequestRule extends AbstractAvailabilityRule<Object, NoWaitingRequestRuleDefinition> {

    private static final Logger log = LoggerFactory.getLogger(NoWaitingRequestRule.class);

    private final NodePublisherByLocale publisher;

    @Inject
    public NoWaitingRequestRule(AvailabilityDefinition availabilityDefinition, NoWaitingRequestRuleDefinition ruleDefinition,
            NodePublisherByLocale publisher) {
        super(availabilityDefinition, ruleDefinition);
        this.publisher = publisher;
    }

    @Override
    protected boolean isAvailableFor(Object item) {
        if (!(item instanceof Node node)) {
            return false;
        }
        try {
            return publisher.waitingRequest(node.getSession().getWorkspace().getName(), node.getPath()).isEmpty();
        } catch (RepositoryException | RuntimeException e) {
            // not known: the engine decides at confirm
            log.debug("Cannot read the waiting request of {}: available", node, e);
            return true;
        }
    }
}
