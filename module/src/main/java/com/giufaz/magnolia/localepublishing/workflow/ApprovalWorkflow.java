package com.giufaz.magnolia.localepublishing.workflow;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import javax.jcr.RepositoryException;

/**
 * Magnolia's approval workflow as the module uses it, with no enterprise type: the implementation is loaded by name
 * where the workflow module is installed ({@link ApprovalWorkflows}).
 */
public interface ApprovalWorkflow {

    /** What is asked for. */
    enum Kind {
        /** Publication by locale: the merged version is published at approval. */
        PUBLISH,
        /** Unpublication by locale of languages other than the default: a version that gives them as not published is published at approval. */
        UNPUBLISH,
        /** The default language was picked: Magnolia's own unpublication request for the whole node. */
        UNPUBLISH_ALL
    }

    /**
     * A request to launch.
     *
     * @param version the version written at the request; null for {@link Kind#UNPUBLISH_ALL}
     * @param requestor name of the user who asks
     * @param comment shown to the approver
     * @param locales the picked locales, the default locale under its own code
     */
    record Request(Kind kind, String workspace, String uuid, String path, String version, String requestor, String comment,
            List<String> locales) {
    }

    /**
     * A request that waits for approval on a node, by locale or Magnolia's own.
     *
     * @param requestor who asked
     * @param since when
     * @param comment the comment of the request, may be null
     */
    record Waiting(String requestor, Date since, String comment) {
    }

    /** @return why the current user may not send a request for this node, in words for an editor; empty when allowed */
    Optional<String> refusal(String workspace, String path) throws RepositoryException;

    /** @return the request that waits for approval on the node, if one does */
    Optional<Waiting> waiting(String workspace, String uuid);

    /**
     * Starts the approval. Returns when the task for the approvers exists.
     *
     * @throws RepositoryException when the workflow did not start
     */
    void launch(Request request) throws RepositoryException;
}
