package com.giufaz.magnolia.localepublishing.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;

import org.apache.jackrabbit.commons.iterator.NodeIteratorAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.giufaz.magnolia.localepublishing.ModuleProperties;
import com.giufaz.magnolia.localepublishing.jcr.PublicationStampReader;
import com.giufaz.magnolia.localepublishing.merge.NodeMergerByLocale;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;
import com.giufaz.magnolia.localepublishing.model.PublicationStamp;
import com.giufaz.magnolia.localepublishing.state.NodePublicationStampCalculator;

import info.magnolia.cms.i18n.I18nContentSupport;
import info.magnolia.rest.RestError;
import info.magnolia.rest.delivery.jcr.NodesResult;
import info.magnolia.test.mock.jcr.MockNode;
import info.magnolia.test.mock.jcr.MockSession;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.UriInfo;

/** The Delivery filter on mock nodes: which requests it touches and what it answers. */
class HiddenLocaleResponseFilterTest {

    private static final Instant MODIFIED = Instant.parse("2026-12-09T10:15:30.123Z");

    private MockNode root;
    private static final PublicationStampReader STAMPS = new PublicationStampReader(new NodePublicationStampCalculator(new NodeMergerByLocale()));

    private Locale negotiated;
    private boolean ietfSite;
    private HiddenLocaleResponseFilter filter;

    @BeforeEach
    void setUp() {
        root = (MockNode) new MockSession("pblitems").getRootNode();
        I18nContentSupport i18n = mock(I18nContentSupport.class);
        when(i18n.getLocale()).thenAnswer(invocation -> negotiated);
        // the site's form of a locale code: de_CH, or de-CH on a site with IETF codes
        when(i18n.getLanguageString(any(Locale.class))).thenAnswer(invocation -> {
            Locale locale = invocation.getArgument(0);
            return ietfSite ? locale.toLanguageTag() : locale.toString();
        });
        filter = new HiddenLocaleResponseFilter(() -> i18n, () -> STAMPS);
    }

    /** A published node with its stamp; valid false = the stamp was written for another modification date. */
    private MockNode published(String name, boolean valid, String... hidden) throws RepositoryException {
        MockNode node = (MockNode) root.addNode(name, "pbld:item");
        Calendar lastModified = Calendar.getInstance();
        lastModified.setTimeInMillis(MODIFIED.toEpochMilli());
        node.setProperty("mgnl:lastModified", lastModified);
        node.setProperty("title", "T");
        node.setProperty("title_de", "T de");
        node.setProperty("title_de_CH", "T ch");
        if (hidden.length > 0) {
            node.setProperty(ModuleProperties.STATE, stamp(node, root, valid ? MODIFIED : MODIFIED.minusSeconds(60), hidden));
        }
        return node;
    }

    private static String stamp(Node node, Node parent, Instant modified, String... hidden) throws RepositoryException {
        Map<String, ActivationStatus> states = new LinkedHashMap<>();
        states.put("en", ActivationStatus.PUBLISHED);
        states.put("fr", ActivationStatus.MODIFIED);
        for (String locale : hidden) {
            states.put(locale, ActivationStatus.NOT_PUBLISHED);
        }
        return PublicationStamp.of(node.getIdentifier(), parent.getIdentifier(), node.getName(), modified, states).toJson();
    }

    private static ContainerRequestContext request(String lang, String acceptLanguage, String version) {
        ContainerRequestContext request = mock(ContainerRequestContext.class);
        UriInfo uriInfo = mock(UriInfo.class);
        MultivaluedHashMap<String, String> query = new MultivaluedHashMap<>();
        if (lang != null) {
            query.putSingle("lang", lang);
        }
        if (version != null) {
            query.putSingle("version", version);
        }
        when(uriInfo.getQueryParameters()).thenReturn(query);
        when(uriInfo.getRequestUri()).thenReturn(URI.create("http://localhost/.rest/delivery/items/x?lang=de"));
        when(request.getUriInfo()).thenReturn(uriInfo);
        when(request.getHeaderString(HttpHeaders.ACCEPT_LANGUAGE)).thenReturn(acceptLanguage);
        return request;
    }

    private static ContainerResponseContext response(Object entity) {
        ContainerResponseContext response = mock(ContainerResponseContext.class);
        when(response.getEntity()).thenReturn(entity);
        when(response.getStatus()).thenReturn(200);
        return response;
    }

    private static List<String> names(NodeIterator nodes) throws RepositoryException {
        List<String> names = new ArrayList<>();
        while (nodes.hasNext()) {
            names.add(nodes.nextNode().getName());
        }
        return names;
    }

    @Test
    void test_requestLanguageOf_followsMagnoliasRules() {
        assertEquals(Optional.empty(), RequestLanguage.of("all", null, () -> Locale.GERMAN));
        assertEquals(Optional.empty(), RequestLanguage.of("ALL", "de", () -> Locale.GERMAN));
        assertEquals(Optional.empty(), RequestLanguage.of(null, null, () -> Locale.GERMAN));
        assertEquals(Optional.empty(), RequestLanguage.of(" ", "*", () -> Locale.GERMAN));
        assertEquals(Optional.of(Locale.GERMAN), RequestLanguage.of("de", null, () -> Locale.GERMAN));
        assertEquals(Optional.of(Locale.GERMAN), RequestLanguage.of(null, "de-CH;q=0.4,de", () -> Locale.GERMAN));
        assertEquals(Optional.of(Locale.ENGLISH), RequestLanguage.of("xx", null, () -> Locale.ENGLISH));
        assertEquals(Optional.empty(), RequestLanguage.of("de", null, () -> null));
    }

    @Test
    void test_filter_singleRead_hiddenLocale_404_noFallback_eachLocaleOnItsOwn() throws RepositoryException {
        MockNode item = published("a", true, "de");
        negotiated = Locale.GERMAN;
        ContainerResponseContext response = response(item);
        filter.filter(request("de", null, null), response);
        verify(response).setStatus(404);
        ArgumentCaptor<Object> entity = ArgumentCaptor.forClass(Object.class);
        verify(response).setEntity(entity.capture());
        assertInstanceOf(RestError.class, entity.getValue());

        // de hidden does not hide de_CH
        negotiated = new Locale("de", "CH");
        response = response(item);
        filter.filter(request("de_CH", null, null), response);
        verify(response, never()).setStatus(404);

        // Accept-Language counts as a preference
        negotiated = Locale.GERMAN;
        response = response(item);
        filter.filter(request(null, "de", null), response);
        verify(response).setStatus(404);
    }

    @Test
    void test_filter_untouched_withoutPreference_forAVersion_withAStampOfAnotherDate() throws RepositoryException {
        negotiated = Locale.GERMAN;
        MockNode item = published("a", true, "de");
        ContainerResponseContext response = response(item);
        filter.filter(request(null, null, null), response);
        verify(response, never()).setEntity(any());
        response = response(item);
        filter.filter(request("de", null, "1.1"), response);
        verify(response, never()).setEntity(any());

        response = response(published("b", false, "de"));
        filter.filter(request("de", null, null), response);
        verify(response, never()).setStatus(404);
    }

    @Test
    void test_filter_siteWithIetfCodes_matchesTheStamp() throws RepositoryException {
        ietfSite = true;
        negotiated = new Locale("de", "CH");
        ContainerResponseContext response = response(published("a", true, "de-CH"));
        filter.filter(request("de-CH", null, null), response);
        verify(response).setStatus(404);
    }

    @Test
    void test_filter_queryResults_hiddenNodesLeftOut_totalCountsWhatIsLeft() throws RepositoryException {
        negotiated = Locale.GERMAN;
        List<Node> nodes = List.of(published("a", true, "de"), published("b", true, "fr"), published("c", false, "de"), published("d", true, "de", "it"));
        ContainerResponseContext response = response(new NodesResult(new NodeIteratorAdapter(nodes), 4L, 1L, 10L));
        filter.filter(request("de", null, null), response);
        ArgumentCaptor<Object> entity = ArgumentCaptor.forClass(Object.class);
        verify(response).setEntity(entity.capture());
        NodesResult result = (NodesResult) entity.getValue();
        assertEquals(2, result.getTotal());
        assertEquals(1L, result.getOffset());
        assertEquals(10L, result.getLimit());
        assertEquals(List.of("b", "c"), names(result.getResults()));
    }

    @Test
    void test_filter_childrenList_hiddenNodesLeftOut() throws RepositoryException {
        negotiated = Locale.ITALIAN;
        List<Node> nodes = List.of(published("a", true, "de"), published("d", true, "de", "it"));
        ContainerResponseContext response = response(new NodeIteratorAdapter(nodes));
        filter.filter(request("it", null, null), response);
        ArgumentCaptor<Object> entity = ArgumentCaptor.forClass(Object.class);
        verify(response).setEntity(entity.capture());
        assertEquals(List.of("a"), names((NodeIterator) entity.getValue()));
    }

    @Test
    void test_filter_nestedNodesInARead_leftOut() throws RepositoryException {
        negotiated = Locale.GERMAN;
        MockNode parent = published("parent", true);
        Calendar lastModified = Calendar.getInstance();
        lastModified.setTimeInMillis(MODIFIED.toEpochMilli());
        MockNode hiddenChild = (MockNode) parent.addNode("hidden", "pbld:item");
        hiddenChild.setProperty("mgnl:lastModified", lastModified);
        hiddenChild.setProperty(ModuleProperties.STATE, stamp(hiddenChild, parent, MODIFIED, "de"));
        parent.addNode("shown", "pbld:item");
        ContainerResponseContext response = response(parent);
        filter.filter(request("de", null, null), response);
        ArgumentCaptor<Object> entity = ArgumentCaptor.forClass(Object.class);
        verify(response).setEntity(entity.capture());
        Node served = (Node) entity.getValue();
        assertEquals(List.of("shown"), names(served.getNodes()));
        assertFalse(served.hasNode("hidden"));
    }

    @Test
    void test_filter_allLanguages_untouched_asOutOfTheBox() throws RepositoryException {
        negotiated = Locale.GERMAN;
        ContainerResponseContext response = response(published("a", true, "de"));
        filter.filter(request("all", null, null), response);
        filter.filter(request("ALL", "de", null), response);
        verify(response, never()).setStatus(404);
        verify(response, never()).setEntity(any());

        // lists too: the endpoint's iterator is not even read
        NodeIterator results = new NodeIteratorAdapter(List.of(published("b", true, "de"), published("c", true)));
        response = response(new NodesResult(results, 2L, 0L, 10L));
        filter.filter(request("all", null, null), response);
        verify(response, never()).setEntity(any());
        assertEquals(0, results.getPosition());
        NodeIterator children = new NodeIteratorAdapter(List.of(published("d", true, "de")));
        response = response(children);
        filter.filter(request("all", null, null), response);
        verify(response, never()).setEntity(any());
        assertEquals(0, children.getPosition());
    }

    /** A node whose stamp cannot be read. */
    private MockNode broken(String name) throws RepositoryException {
        MockNode node = spy(published(name, true, "de"));
        doThrow(new RepositoryException("stamp cannot be read")).when(node).hasProperty(ModuleProperties.STATE);
        return node;
    }

    @Test
    void test_filter_failureOnASingleRead_failsOpen_magnoliasAnswerUnchanged() throws RepositoryException {
        negotiated = Locale.GERMAN;
        ContainerResponseContext response = response(broken("a"));
        filter.filter(request("de", null, null), response);
        verify(response, never()).setStatus(org.mockito.ArgumentMatchers.anyInt());
        verify(response, never()).setEntity(any());

        // the negotiated locale cannot be read
        HiddenLocaleResponseFilter noI18n = new HiddenLocaleResponseFilter(() -> {
            throw new IllegalStateException("no i18n support");
        }, () -> STAMPS);
        response = response(published("b", true, "de"));
        noI18n.filter(request("de", null, null), response);
        verify(response, never()).setStatus(org.mockito.ArgumentMatchers.anyInt());
        verify(response, never()).setEntity(any());
    }

    @Test
    void test_filter_failureOnAList_failsOpen_everyNodeServed_totalAsMagnoliaCountedIt() throws RepositoryException {
        negotiated = Locale.GERMAN;
        List<Node> nodes = List.of(published("a", true, "de"), broken("b"), published("c", true));
        ContainerResponseContext response = response(new NodesResult(new NodeIteratorAdapter(nodes), 7L, 2L, 3L));
        filter.filter(request("de", null, null), response);
        verify(response, never()).setStatus(org.mockito.ArgumentMatchers.anyInt());
        ArgumentCaptor<Object> entity = ArgumentCaptor.forClass(Object.class);
        verify(response).setEntity(entity.capture());
        NodesResult result = (NodesResult) entity.getValue();
        assertEquals(7, result.getTotal());
        assertEquals(2L, result.getOffset());
        assertEquals(3L, result.getLimit());
        List<Node> served = new ArrayList<>();
        result.getResults().forEachRemaining(node -> served.add((Node) node));
        assertEquals(nodes, served, "the endpoint's own nodes, not wrapped, the hidden one included");

        response = response(new NodeIteratorAdapter(nodes));
        filter.filter(request("de", null, null), response);
        entity = ArgumentCaptor.forClass(Object.class);
        verify(response).setEntity(entity.capture());
        assertEquals(List.of("a", "b", "c"), names((NodeIterator) entity.getValue()));
    }

    @Test
    void test_evaluateNode_failure_failsOpen_theChildIsShown() throws RepositoryException {
        negotiated = Locale.GERMAN;
        HiddenLocaleDecorator decorator = new HiddenLocaleDecorator("de", STAMPS);
        assertFalse(decorator.evaluateNode(published("a", true, "de")));
        assertTrue(decorator.evaluateNode(broken("b")));
    }

    @Test
    void test_filter_otherEntitiesAndErrors_untouched() throws RepositoryException {
        negotiated = Locale.GERMAN;
        ContainerResponseContext response = response("text");
        filter.filter(request("de", null, null), response);
        verify(response, never()).setEntity(any());
        ContainerResponseContext notFound = response(published("a", true, "de"));
        when(notFound.getStatus()).thenReturn(404);
        filter.filter(request("de", null, null), notFound);
        verify(notFound, never()).setEntity(any());
    }
}
