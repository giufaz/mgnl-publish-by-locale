package com.giufaz.magnolia.localepublishing.ui.activation;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.config.PublishByLocaleAppConfig;
import com.giufaz.magnolia.localepublishing.config.ResolvedAppConfig;

import info.magnolia.config.registry.Registry;
import info.magnolia.config.source.decoration.DecoratingConfigurationSource;
import info.magnolia.event.EventBus;
import info.magnolia.event.SystemEventBus;
import info.magnolia.map2bean.Map2BeanTransformer;
import info.magnolia.ui.api.app.AppDescriptor;
import info.magnolia.ui.api.app.registry.AppDescriptorRegistry;
import info.magnolia.ui.api.app.registry.AppRegistryEvent;
import info.magnolia.ui.api.app.registry.AppRegistryEventType;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * Applies the apps of the module config at start and after each config change: one decorator per app in Magnolia's chain,
 * only for the apps that changed, after the module's repeated restarts settle; on any problem the apps stay as they are.
 */
public class AppActivation {

    private static final Logger log = LoggerFactory.getLogger(AppActivation.class);
    private static final long DEBOUNCE_MS = 1000;

    private final AppDescriptorRegistry registry;
    private final Map2BeanTransformer map2Bean;
    private final EventBus systemEventBus;
    private final DecoratorChain chain;
    private final AppActionsTransformer transformer = new AppActionsTransformer();
    private final long debounceMs;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "publish-by-locale-apps");
        thread.setDaemon(true);
        return thread;
    });
    private ScheduledFuture<?> pending;
    private boolean brokenLogged;
    // The app configs applied last, by app name. Written by the debounce thread, read by the tests
    private volatile Map<String, ResolvedAppConfig> applied = Map.of();

    @Inject
    public AppActivation(AppDescriptorRegistry registry, Map2BeanTransformer map2Bean,
            @Named(SystemEventBus.NAME) EventBus systemEventBus) {
        this(registry, map2Bean, systemEventBus, new DecoratorChain(), DEBOUNCE_MS);
    }

    AppActivation(AppDescriptorRegistry registry, Map2BeanTransformer map2Bean, EventBus systemEventBus,
            DecoratorChain chain, long debounceMs) {
        this.registry = registry;
        this.map2Bean = map2Bean;
        this.systemEventBus = systemEventBus;
        this.chain = chain;
        this.debounceMs = debounceMs;
    }

    public synchronized void apply(Map<String, PublishByLocaleAppConfig> configuredApps) {
        // Debounce: the update scheduled by the previous call is dropped if it hasn't run yet
        if (pending != null) {
            pending.cancel(false);
        }
        // The module bean is changed in place by Magnolia: what counts is the config at this call
        Map<String, ResolvedAppConfig> snapshot = resolve(configuredApps);
        List<String> withoutNodeTypes = withoutNodeTypes(configuredApps);
        pending = executor.schedule(() -> {
            try {
                // Said here, not at the call: a config applied half-way by the first restarts is not a mistake
                withoutNodeTypes.forEach(name -> log.warn(
                        "[publish-by-locale] App {} left as it is: apps.{}.nodeTypes is required", name, name));
                applyNow(snapshot);
            } catch (RuntimeException | LinkageError e) {
                log.error("[publish-by-locale] Can't apply the module config to the apps", e);
            }
        }, debounceMs, TimeUnit.MILLISECONDS);
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    // The apps to decorate: enabled, with at least one node type
    static Map<String, ResolvedAppConfig> resolve(Map<String, PublishByLocaleAppConfig> configuredApps) {
        Map<String, ResolvedAppConfig> resolved = new LinkedHashMap<>();
        configuredApps.forEach((name, app) -> {
            if (app != null && app.isEnabled() && !app.getNodeTypes().isEmpty()) {
                resolved.put(name, new ResolvedAppConfig(name, app.getNodeTypes()));
            }
        });
        return resolved;
    }

    // Enabled apps of the config that can't be decorated
    static List<String> withoutNodeTypes(Map<String, PublishByLocaleAppConfig> configuredApps) {
        return configuredApps.entrySet().stream()
                .filter(entry -> entry.getValue() == null
                        || entry.getValue().isEnabled() && entry.getValue().getNodeTypes().isEmpty())
                .map(Map.Entry::getKey)
                .toList();
    }

    synchronized void applyNow(Map<String, ResolvedAppConfig> apps) {
        if (apps.equals(applied)) {
            log.debug("[publish-by-locale] Module restarted, apps unchanged: {}", apps.values());
            return;
        }
        List<DecoratingConfigurationSource<AppDescriptor>> sources;
        try {
            sources = chain.sources(registry);
        } catch (RuntimeException | LinkageError e) {
            logBroken(apps, e);
            return;
        }
        Map<String, ResolvedAppConfig> previous = applied;
        Set<String> changed = new LinkedHashSet<>();
        previous.forEach((name, app) -> {
            if (!apps.containsKey(name)) {
                // Decorators are equal by app name: this removes the one in the chain
                AppActionsDecorator old = new AppActionsDecorator(app, transformer, map2Bean);
                sources.forEach(source -> source.removeDecorator(old));
                changed.add(name);
            }
        });
        apps.forEach((name, app) -> {
            if (!app.equals(previous.get(name))) {
                // addDecorator removes an equal decorator first: the new one replaces the app's old one
                AppActionsDecorator decorator = new AppActionsDecorator(app, transformer, map2Bean);
                sources.forEach(source -> source.addDecorator(decorator));
                changed.add(name);
            }
        });
        applied = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(apps));
        changed.forEach(this::fireReregistered);
        log.info("[publish-by-locale] Actions on apps {} (changed: {})", apps.values(), changed);
    }

    // Once: the same failure comes back at every module restart
    private void logBroken(Map<String, ResolvedAppConfig> apps, Throwable problem) {
        if (brokenLogged) {
            log.debug("[publish-by-locale] Apps still not decorated: {}", problem.toString());
            return;
        }
        brokenLogged = true;
        log.error("""
                [publish-by-locale] The apps of the module config {} did NOT get the actions "Publish by locale" and \
                "Unpublish by locale", and every app is left as it is:
                  the module adds them through Magnolia internals that are not as expected in this Magnolia version ({}).
                  Fix: update mgnl-publish-by-locale if there is a newer version, or add the two actions to each app with \
                a YAML decoration (see "Adding the actions by hand" in the module's README).""",
                apps.keySet(), problem.getMessage(), problem);
    }

    // Running AdminCentral sessions pick up the changed app definition. An app of the config that does not exist
    // (yet) is not an error: its decorator waits in the chain and applies when the app is registered
    private void fireReregistered(String appName) {
        try {
            var metadata = registry.getProvider(appName).getMetadata();
            systemEventBus.fireEvent(new AppRegistryEvent(metadata, AppRegistryEventType.REREGISTERED));
        } catch (Registry.NoSuchDefinitionException e) {
            log.info("[publish-by-locale] App {} of the module config does not exist (yet)", appName);
        }
    }

    /** The app configs applied last, by app name. */
    public Map<String, ResolvedAppConfig> getAppliedApps() {
        return applied;
    }

    /**
     * For the tests: the applied apps, how many decorators the chain(s) of the app registry hold in all and how many of
     * them are this module's (with their apps), and how many definitions the module decorated since the start.
     */
    public Map<String, Object> diagnostics() {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, List<String>> appliedApps = new LinkedHashMap<>();
        applied.forEach((name, app) -> appliedApps.put(name, app.nodeTypes()));
        result.put("applied", appliedApps);
        result.put("decorations", AppActionsDecorator.decorations());
        try {
            List<DecoratingConfigurationSource<AppDescriptor>> sources = chain.sources(registry);
            int all = 0;
            List<String> own = new java.util.ArrayList<>();
            for (DecoratingConfigurationSource<AppDescriptor> source : sources) {
                Collection<?> decorators = chain.decorators(source);
                if (decorators == null) {
                    all = -1;
                    break;
                }
                all += decorators.size();
                // Magnolia wraps each decorator in a caching one, whose toString is the wrapped one's
                decorators.stream().map(String::valueOf)
                        .filter(text -> text.startsWith("Java decorator of " + AppActionsDecorator.MODULE + " "))
                        .forEach(own::add);
            }
            java.util.Collections.sort(own);
            result.put("sources", sources.size());
            result.put("decorators", all);
            result.put("ownDecorators", own);
        } catch (RuntimeException | LinkageError e) {
            result.put("error", e.toString());
        }
        return result;
    }
}
