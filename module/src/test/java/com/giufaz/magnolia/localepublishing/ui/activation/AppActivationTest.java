package com.giufaz.magnolia.localepublishing.ui.activation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.config.PublishByLocaleAppConfig;
import com.giufaz.magnolia.localepublishing.config.ResolvedAppConfig;

import info.magnolia.config.registry.DefinitionMetadata;
import info.magnolia.config.registry.DefinitionProvider;
import info.magnolia.config.registry.Registry;
import info.magnolia.config.registry.decoration.DefinitionDecorator;
import info.magnolia.config.source.decoration.DecoratingConfigurationSource;
import info.magnolia.event.EventBus;
import info.magnolia.ui.api.app.AppDescriptor;
import info.magnolia.ui.api.app.registry.AppDescriptorRegistry;
import info.magnolia.ui.api.app.registry.AppRegistryEvent;

class AppActivationTest {

    private AppDescriptorRegistry registry;
    private EventBus eventBus;
    private DecoratorChain chain;
    private DecoratingConfigurationSource<AppDescriptor> source;
    private final List<String> added = new ArrayList<>();
    private final List<String> removed = new ArrayList<>();
    private final List<String> events = new ArrayList<>();
    private AppActivation activation;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        registry = mock(AppDescriptorRegistry.class);
        eventBus = mock(EventBus.class);
        chain = mock(DecoratorChain.class);
        source = mock(DecoratingConfigurationSource.class);
        when(chain.sources(registry)).thenReturn(List.of(source));
        org.mockito.Mockito.doAnswer(call -> added.add(String.valueOf((Object) call.getArgument(0)))).when(source).addDecorator(any());
        org.mockito.Mockito.doAnswer(call -> removed.add(String.valueOf((Object) call.getArgument(0)))).when(source).removeDecorator(any());
        when(registry.getProvider(org.mockito.ArgumentMatchers.anyString())).thenAnswer(call -> {
            String name = call.getArgument(0);
            if (name.startsWith("missing")) {
                throw new Registry.NoSuchDefinitionException(name);
            }
            DefinitionMetadata metadata = mock(DefinitionMetadata.class);
            when(metadata.getName()).thenReturn(name);
            DefinitionProvider<AppDescriptor> provider = mock(DefinitionProvider.class);
            when(provider.getMetadata()).thenReturn(metadata);
            return provider;
        });
        org.mockito.Mockito.doAnswer(call -> {
            events.add(((AppRegistryEvent) call.getArgument(0)).getAppDescriptorMetadata().getName());
            return null;
        }).when(eventBus).fireEvent(any());
        activation = new AppActivation(registry, null, eventBus, chain, 100);
    }

    private static PublishByLocaleAppConfig app(boolean enabled, String... nodeTypes) {
        PublishByLocaleAppConfig app = new PublishByLocaleAppConfig();
        app.setEnabled(enabled);
        app.setNodeTypes(new ArrayList<>(List.of(nodeTypes)));
        return app;
    }

    private static Map<String, ResolvedAppConfig> resolved(Object... nameThenNodeTypes) {
        Map<String, ResolvedAppConfig> apps = new LinkedHashMap<>();
        for (int i = 0; i < nameThenNodeTypes.length; i += 2) {
            String name = (String) nameThenNodeTypes[i];
            apps.put(name, new ResolvedAppConfig(name, List.of(((String) nameThenNodeTypes[i + 1]).split(","))));
        }
        return apps;
    }

    // --- config → apps ---

    @Test
    void test_resolve_onlyEnabledAppsWithNodeTypes() {
        Map<String, PublishByLocaleAppConfig> config = new LinkedHashMap<>();
        config.put("pages-app", app(true, "mgnl:page"));
        config.put("items", app(false, "pbld:item"));
        config.put("noTypes", app(true));
        config.put("nothing", null);

        assertEquals(resolved("pages-app", "mgnl:page"), AppActivation.resolve(config));
        assertEquals(List.of("noTypes", "nothing"), AppActivation.withoutNodeTypes(config));
    }

    @Test
    void test_resolve_enabled_isTheDefault() {
        assertTrue(new PublishByLocaleAppConfig().isEnabled());
    }

    // --- applying ---

    @Test
    void test_applyNow_emptyConfig_touchesNothing() {
        activation.applyNow(Map.of());

        verifyNoInteractions(chain, source, eventBus);
        assertEquals(Map.of(), activation.getAppliedApps());
    }

    @Test
    void test_applyNow_eachApp_getsItsOwnDecoratorAndAnEvent() {
        activation.applyNow(resolved("pages-app", "mgnl:page", "items", "pbld:item"));

        assertEquals(2, added.size());
        assertTrue(added.get(0).contains("pages-app") && added.get(1).contains("items"), added.toString());
        assertEquals(List.of(), removed);
        assertEquals(List.of("pages-app", "items"), events);
        assertEquals(resolved("pages-app", "mgnl:page", "items", "pbld:item"), activation.getAppliedApps());
    }

    @Test
    void test_applyNow_sameConfigAgain_touchesNothing() {
        activation.applyNow(resolved("items", "pbld:item"));
        added.clear();
        events.clear();

        activation.applyNow(resolved("items", "pbld:item"));

        assertEquals(List.of(), added);
        assertEquals(List.of(), removed);
        assertEquals(List.of(), events);
        verify(chain, times(1)).sources(registry);
    }

    @Test
    void test_applyNow_changedApps_areTheOnlyOnesTouched() {
        activation.applyNow(resolved("pages-app", "mgnl:page", "items", "pbld:item", "old", "x:y"));
        added.clear();
        events.clear();

        // items: other node types; old: dropped; new: added; pages-app: unchanged
        activation.applyNow(resolved("pages-app", "mgnl:page", "items", "pbld:item,mgnl:folder", "new", "a:b"));

        assertEquals(1, removed.size());
        assertTrue(removed.get(0).contains("old"), removed.toString());
        assertEquals(2, added.size());
        assertTrue(added.get(0).contains("items") && added.get(0).contains("mgnl:folder"), added.toString());
        assertTrue(added.get(1).contains("new"), added.toString());
        assertEquals(List.of("old", "items", "new"), events);
    }

    @Test
    void test_applyNow_disabledOrDroppedApp_losesItsDecorator() {
        activation.applyNow(resolved("items", "pbld:item"));
        events.clear();

        activation.applyNow(Map.of());

        assertEquals(1, removed.size());
        assertTrue(removed.get(0).contains("items"));
        assertEquals(List.of("items"), events);
        assertEquals(Map.of(), activation.getAppliedApps());
    }

    @Test
    void test_applyNow_missingApp_getsItsDecoratorAndNoEvent() {
        activation.applyNow(resolved("missing-app", "a:b"));

        assertEquals(1, added.size());
        assertEquals(List.of(), events);
        verify(eventBus, never()).fireEvent(any());
        assertEquals(resolved("missing-app", "a:b"), activation.getAppliedApps());
    }

    @Test
    void test_applyNow_unexpectedInternals_touchesNothingAndRetriesAtTheNextChange() {
        when(chain.sources(registry)).thenThrow(new IllegalStateException("can't read the field"));

        activation.applyNow(resolved("items", "pbld:item"));
        activation.applyNow(resolved("items", "pbld:item"));

        verifyNoInteractions(source, eventBus);
        assertEquals(Map.of(), activation.getAppliedApps());
        verify(chain, times(2)).sources(registry);
    }

    // --- debounce ---

    @Test
    void test_apply_severalCallsInARow_applyTheLastOneOnly() throws Exception {
        Map<String, PublishByLocaleAppConfig> config = new LinkedHashMap<>();
        // as Magnolia does: the same map, changed in place between the restarts of the module
        activation.apply(config);
        config.put("items", app(true, "pbld:item"));
        activation.apply(config);
        config.put("pages-app", app(true, "mgnl:page"));
        activation.apply(config);
        config.get("items").setNodeTypes(new ArrayList<>(List.of("pbld:item", "mgnl:folder")));
        activation.apply(config);
        // changed after the last call: not seen (the config is read at the call)
        config.put("late", app(true, "x:y"));

        Thread.sleep(600);

        assertEquals(resolved("items", "pbld:item,mgnl:folder", "pages-app", "mgnl:page"), activation.getAppliedApps());
        assertEquals(2, added.size());
        verify(chain, times(1)).sources(registry);
    }

    // --- the decorator ---

    @Test
    void test_equals_decoratorsOfTheSameApp_areEqualWhateverTheirNodeTypes() {
        AppActionsDecorator one = new AppActionsDecorator(new ResolvedAppConfig("items", List.of("a:b")), null, null);
        AppActionsDecorator other = new AppActionsDecorator(new ResolvedAppConfig("items", List.of("c:d")), null, null);
        AppActionsDecorator another = new AppActionsDecorator(new ResolvedAppConfig("pages-app", List.of("a:b")), null, null);

        assertEquals(one, other);
        assertEquals(one.hashCode(), other.hashCode());
        assertNotEquals(one, another);
        assertEquals("publish-by-locale", one.metadata().getSourceModule());
        assertTrue(one.appliesByReferenceIdOnly());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aDecoratorAppliesToItsAppOnlyAndLeavesAnInvalidDefinitionAlone() {
        AppActionsDecorator decorator = new AppActionsDecorator(new ResolvedAppConfig("items", List.of("a:b")), null, null);
        DefinitionProvider<AppDescriptor> items = registry.getProvider("items");
        DefinitionProvider<AppDescriptor> other = registry.getProvider("other");

        assertTrue(decorator.appliesTo(items));
        assertTrue(!decorator.appliesTo(other));
        when(items.isValid()).thenReturn(false);
        assertSame(items, decorator.decorate(items));
        // fail-open: a definition that can't be read stays as it is
        when(items.isValid()).thenReturn(true);
        when(items.getRaw()).thenThrow(new IllegalStateException("broken"));
        assertSame(items, ((DefinitionDecorator<AppDescriptor>) decorator).decorate(items));
    }
}
