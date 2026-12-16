package com.giufaz.magnolia.localepublishing.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;

import org.apache.jackrabbit.commons.iterator.NodeIteratorAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.jcr.PublicationStampReader;

import info.magnolia.cms.i18n.I18nContentSupport;
import info.magnolia.objectfactory.Components;
import info.magnolia.rest.RestError;
import info.magnolia.rest.delivery.jcr.NodesResult;
import info.magnolia.rest.delivery.jcr.v2.ConfiguredFiltering;
import jakarta.annotation.Priority;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.ext.Provider;

/**
 * Delivery endpoint v2: a node whose valid stamp hides the requested locale answers 404 (no fallback) and is left out of
 * lists, query results (total and paging count what is left) and the children of a served node. On a failure Magnolia's
 * answer goes through unchanged.
 */
@Provider
@ConfiguredFiltering
@Priority(HiddenLocaleResponseFilter.PRIORITY)
public class HiddenLocaleResponseFilter implements ContainerResponseFilter {

    /** Before Magnolia's i18n filter (5001) and node wrappers (5000): it gets the endpoint's own entities and its wrapper ends under theirs. */
    public static final int PRIORITY = 5400;

    private static final String VERSION_PARAM = "version";

    private static final Logger log = LoggerFactory.getLogger(HiddenLocaleResponseFilter.class);

    private final Supplier<I18nContentSupport> i18n;
    private final Supplier<PublicationStampReader> stampReader;

    // created by RESTEasy (META-INF/services): no injection, so the components come from Magnolia's component provider
    public HiddenLocaleResponseFilter() {
        this(() -> Components.getComponent(I18nContentSupport.class), () -> Components.getComponent(PublicationStampReader.class));
    }

    HiddenLocaleResponseFilter(Supplier<I18nContentSupport> i18n, Supplier<PublicationStampReader> stampReader) {
        this.i18n = i18n;
        this.stampReader = stampReader;
    }

    @Override
    public void filter(ContainerRequestContext request, ContainerResponseContext response) {
        Object entity = response.getEntity();
        if (response.getStatus() != Status.OK.getStatusCode() || isVersionRequest(request)
                || !(entity instanceof Node || entity instanceof NodesResult || entity instanceof NodeIterator)) {
            return;
        }
        String path = request.getUriInfo().getRequestUri().getPath();
        HiddenLocaleDecorator decorator;
        try {
            Optional<Locale> locale = RequestLanguage.of(request.getUriInfo().getQueryParameters().getFirst(RequestLanguage.LANG_PARAM),
                    request.getHeaderString(HttpHeaders.ACCEPT_LANGUAGE), () -> i18n.get().getLocale());
            if (locale.isEmpty()) {
                return;
            }
            decorator = new HiddenLocaleDecorator(i18n.get().getLanguageString(locale.get()), stampReader.get());
        } catch (RuntimeException e) {
            failOpen(path, e);
            return;
        }
        if (entity instanceof Node node) {
            filterNode(response, decorator, node, path);
        } else {
            filterList(response, decorator, entity, path);
        }
    }

    private static void filterNode(ContainerResponseContext response, HiddenLocaleDecorator decorator, Node node, String path) {
        try {
            if (decorator.isHidden(node)) {
                response.setStatus(Status.NOT_FOUND.getStatusCode());
                response.setEntity(new RestError("pathNotFound", "Node " + node.getPath() + " not found"));
            } else {
                response.setEntity(decorator.wrapNode(node));
            }
        } catch (RepositoryException | RuntimeException e) {
            failOpen(path, e);
        }
    }

    // an iterator can be read once: on a failure the nodes read here are served, all of them, with Magnolia's total
    private static void filterList(ContainerResponseContext response, HiddenLocaleDecorator decorator, Object entity, String path) {
        NodesResult result = entity instanceof NodesResult r ? r : null;
        List<Node> listed = nodes(result != null ? result.getResults() : (NodeIterator) entity);
        try {
            List<Node> kept = decorator.keep(listed);
            response.setEntity(result == null ? new NodeIteratorAdapter(kept)
                    : new NodesResult(new NodeIteratorAdapter(kept), (long) kept.size(), result.getOffset(), result.getLimit()));
        } catch (RepositoryException | RuntimeException e) {
            failOpen(path, e);
            response.setEntity(result == null ? new NodeIteratorAdapter(listed) : unchanged(result, listed));
        }
    }

    private static NodesResult unchanged(NodesResult result, List<Node> listed) {
        Integer total = result.getTotal();
        return total == null ? new NodesResult(new NodeIteratorAdapter(listed), total)
                : new NodesResult(new NodeIteratorAdapter(listed), total.longValue(), result.getOffset(), result.getLimit());
    }

    private static void failOpen(String path, Exception e) {
        log.error("Cannot tell which locales are not published for {}: serving Magnolia's answer unchanged", path, e);
    }

    private static List<Node> nodes(NodeIterator iterator) {
        List<Node> nodes = new ArrayList<>();
        while (iterator.hasNext()) {
            nodes.add(iterator.nextNode());
        }
        return nodes;
    }

    private static boolean isVersionRequest(ContainerRequestContext request) {
        String version = request.getUriInfo().getQueryParameters().getFirst(VERSION_PARAM);
        return version != null && !version.isBlank();
    }
}
