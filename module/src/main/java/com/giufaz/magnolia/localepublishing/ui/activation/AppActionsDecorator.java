package com.giufaz.magnolia.localepublishing.ui.activation;

import static info.magnolia.config.converters.RawDefinitionViewToMapConverter.rawViewToMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.giufaz.magnolia.localepublishing.config.ResolvedAppConfig;

import info.magnolia.config.registry.DefinitionProvider;
import info.magnolia.config.registry.DefinitionProviderBuilder;
import info.magnolia.config.registry.DefinitionRawView;
import info.magnolia.config.registry.decoration.DefinitionDecorator;
import info.magnolia.config.registry.decoration.DefinitionDecoratorMetadata;
import info.magnolia.config.source.DefinitionProviderWrapperWithProxyFallback;
import info.magnolia.config.source.raw.DefinitionRawViewMapWrapper;
import info.magnolia.map2bean.Map2BeanTransformer;
import info.magnolia.transformer.TransformationResult;
import info.magnolia.ui.api.app.AppDescriptor;

/**
 * Java decorator of one app, in Magnolia's decorator chain of the app registry: raw definition, {@link AppActionsTransformer},
 * bean, as for a YAML decoration. Equal by app name, so a new one replaces the old one.
 */
final class AppActionsDecorator implements DefinitionDecorator<AppDescriptor> {

    static final String MODULE = "publish-by-locale";

    private static final Logger log = LoggerFactory.getLogger(AppActionsDecorator.class);
    // How many definitions were decorated since the start, for the tests: lookups must not decorate again
    private static final AtomicLong DECORATIONS = new AtomicLong();

    private final ResolvedAppConfig app;
    private final AppActionsTransformer transformer;
    private final Map2BeanTransformer map2Bean;
    private final long createdAt = System.currentTimeMillis();

    AppActionsDecorator(ResolvedAppConfig app, AppActionsTransformer transformer, Map2BeanTransformer map2Bean) {
        this.app = app;
        this.transformer = transformer;
        this.map2Bean = map2Bean;
    }

    static long decorations() {
        return DECORATIONS.get();
    }

    ResolvedAppConfig app() {
        return app;
    }

    // The module's place in the module order is the decorator's place in the chain
    @Override
    public DefinitionDecoratorMetadata metadata() {
        return () -> MODULE;
    }

    @Override
    public boolean appliesTo(DefinitionProvider<AppDescriptor> provider) {
        return provider != null && provider.getMetadata() != null && app.name().equals(provider.getMetadata().getName());
    }

    // Magnolia 6.4.11+: appliesTo depends on the app name only, so Magnolia may cache which decorators apply to an app.
    // No @Override on purpose: the method does not exist in 6.4.10, where the jar must still compile and run
    public boolean appliesByReferenceIdOnly() {
        return true;
    }

    // Fail-open: on any error the app stays as it is
    @Override
    @SuppressWarnings("unchecked")
    public DefinitionProvider<AppDescriptor> decorate(DefinitionProvider<AppDescriptor> provider) {
        if (!provider.isValid()) {
            return provider;
        }
        try {
            DefinitionRawView raw = provider.getRaw();
            Map<String, Object> source = raw instanceof DefinitionRawViewMapWrapper wrapper ? wrapper.getRawMap()
                    : rawViewToMap(raw);
            Map<String, Object> decorated = transformer.transform(source, app.nodeTypes());
            TransformationResult<AppDescriptor> result = map2Bean.transform(decorated,
                    (Class<AppDescriptor>) provider.getMetadata().getType().baseClass());
            List<DefinitionDecorator<AppDescriptor>> decorators = new ArrayList<>(provider.getDecorators());
            decorators.add(this);
            DefinitionProvider<AppDescriptor> built = DefinitionProviderBuilder.<AppDescriptor>newBuilder()
                    .metadata(provider.getMetadata())
                    .rawView(new DefinitionRawViewMapWrapper(decorated))
                    .decorators(decorators)
                    .withLastModifed(Math.max(provider.getLastModified(), createdAt))
                    .buildFromTransformationResult(result);
            DECORATIONS.incrementAndGet();
            log.debug("[publish-by-locale] Actions added to app {}", app.name());
            return new DefinitionProviderWrapperWithProxyFallback<>(built, provider.get());
        } catch (RuntimeException e) {
            log.warn("[publish-by-locale] Can't add the actions to app {}, leaving it unchanged", app.name(), e);
            return provider;
        }
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AppActionsDecorator decorator && decorator.app.name().equals(app.name());
    }

    @Override
    public int hashCode() {
        return app.name().hashCode();
    }

    @Override
    public String toString() {
        return "Java decorator of " + MODULE + " for app " + app.name() + " " + app.nodeTypes();
    }
}
