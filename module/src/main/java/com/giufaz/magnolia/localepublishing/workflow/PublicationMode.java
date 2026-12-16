package com.giufaz.magnolia.localepublishing.workflow;

/**
 * How the two actions act in an app: as Magnolia's own Publish action of that app does ({@link PublicationModes}).
 */
public enum PublicationMode {
    /** At once. */
    DIRECT,
    /** Through Magnolia's approval workflow: the action sends a request, the approval publishes. */
    WORKFLOW
}
