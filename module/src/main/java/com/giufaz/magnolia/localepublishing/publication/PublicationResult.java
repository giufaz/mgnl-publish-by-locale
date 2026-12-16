package com.giufaz.magnolia.localepublishing.publication;

import java.util.Map;
import java.util.Set;

import com.giufaz.magnolia.localepublishing.model.ActivationStatus;

/**
 * What a publication or unpublication by locale did.
 *
 * @param version the version published; null when none was
 * @param picked the locales asked for, as the site writes them
 * @param statuses the status of each locale written in the stamp; empty after Magnolia's Unpublish of the whole node
 * @param keptModified some locale is behind, so Magnolia shows the node as modified, not as published
 */
public record PublicationResult(Outcome outcome, String path, String version, Set<String> picked, Set<String> notPublished,
        Map<String, ActivationStatus> statuses, boolean keptModified, boolean firstPublication) {

    public enum Outcome {
        PUBLISHED,
        /** Sent to the approval workflow: the version is written, published at approval; statuses are empty. */
        REQUESTED,
        /** Unpublication by locale: the locales are hidden, the content is as it was online. */
        HIDDEN,
        /** The default locale was picked in an unpublication: Magnolia's Unpublish of the whole node. */
        UNPUBLISHED,
        /** Every picked locale was already hidden: nothing was written. */
        NOTHING_TO_DO
    }
}
