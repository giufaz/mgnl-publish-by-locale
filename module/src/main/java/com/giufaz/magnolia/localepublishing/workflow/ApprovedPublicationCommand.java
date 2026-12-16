package com.giufaz.magnolia.localepublishing.workflow;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.publication.NodePublisherByLocale;
import com.giufaz.magnolia.localepublishing.publication.PublicationResult;

import info.magnolia.commands.MgnlCommand;
import info.magnolia.context.Context;
import jakarta.inject.Inject;

/**
 * Run by Magnolia's workflow when a request by locale is approved: publishes the version written at the request. A failure
 * is thrown, the only way to make the task fail (with Retry).
 */
public class ApprovedPublicationCommand extends MgnlCommand {

    public static final String CATALOG = "publish-by-locale";
    public static final String NAME = "publishApproved";
    /** Request data: "publish" or "unpublish". */
    public static final String OPERATION = "pblOperation";
    /** Request data: the picked locales. */
    public static final String LOCALES = "pblLocales";

    private static final Logger log = LoggerFactory.getLogger(ApprovedPublicationCommand.class);

    private final NodePublisherByLocale publisher;

    @Inject
    public ApprovedPublicationCommand(NodePublisherByLocale publisher) {
        this.publisher = publisher;
    }

    @Override
    public boolean execute(Context context) throws Exception {
        Map<String, Object> request = new LinkedHashMap<>(context.getAttributes(Context.LOCAL_SCOPE));
        String workspace = string(request, Context.ATTRIBUTE_REPOSITORY);
        String uuid = string(request, Context.ATTRIBUTE_UUID);
        String version = string(request, Context.ATTRIBUTE_VERSION);
        if (workspace == null || uuid == null || version == null) {
            throw new IllegalStateException("Approved publication by locale without " + Context.ATTRIBUTE_REPOSITORY + ", "
                    + Context.ATTRIBUTE_UUID + " or " + Context.ATTRIBUTE_VERSION + ": " + request.keySet());
        }
        PublicationResult result = publisher.publishApproved(workspace, uuid, version, string(request, Context.ATTRIBUTE_USERNAME), request);
        log.debug("Approved {} by locale {} of {}: {}", request.get(OPERATION), request.get(LOCALES), result.path(), result);
        return true;
    }

    private static String string(Map<String, Object> request, String key) {
        Object value = request.get(key);
        return value == null || value.toString().isBlank() ? null : value.toString();
    }
}
