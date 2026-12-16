package com.giufaz.magnolia.localepublishing.ui.activation;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import info.magnolia.config.registry.AbstractRegistry;
import info.magnolia.config.source.ConfigurationSource;
import info.magnolia.config.source.composite.CompositeConfigurationSource;
import info.magnolia.config.source.decoration.DecoratingConfigurationSource;
import info.magnolia.ui.api.app.AppDescriptor;
import info.magnolia.ui.api.app.registry.AppDescriptorRegistry;

/**
 * The one place that reads Magnolia internals: two private fields (stable from 6.3.27 to 6.4.12) lead to the decorator
 * chain(s) of the app registry; if they change, {@link #sources} throws and the apps stay as they are.
 */
class DecoratorChain {

    static final String REGISTRY_FIELD = "configurationSource";
    static final String COMPOSITE_FIELD = "delegates";
    // Read by the diagnostics only
    static final String DECORATORS_FIELD = "definitionDecorators";

    /**
     * @return the decorating sources of the registry, at least one
     * @throws IllegalStateException with what was not found: the internals changed, or the registry is not bound yet
     */
    List<DecoratingConfigurationSource<AppDescriptor>> sources(AppDescriptorRegistry registry) {
        Object source = read(AbstractRegistry.class, REGISTRY_FIELD, registry);
        if (source == null) {
            throw new IllegalStateException("the app registry is not bound to a configuration source");
        }
        List<DecoratingConfigurationSource<AppDescriptor>> found = new ArrayList<>();
        collect(source, found, 0);
        if (found.isEmpty()) {
            throw new IllegalStateException("no " + DecoratingConfigurationSource.class.getSimpleName()
                    + " in the configuration source of the app registry (" + source.getClass().getName() + ")");
        }
        return found;
    }

    /** The decorators in a chain, for the tests; null if they can't be read. */
    Collection<?> decorators(DecoratingConfigurationSource<AppDescriptor> source) {
        try {
            return read(DecoratingConfigurationSource.class, DECORATORS_FIELD, source) instanceof Collection<?> set
                    ? List.copyOf(set) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private void collect(Object source, List<DecoratingConfigurationSource<AppDescriptor>> found, int depth) {
        if (source instanceof DecoratingConfigurationSource<?> decorating) {
            found.add((DecoratingConfigurationSource<AppDescriptor>) decorating);
        } else if (source instanceof CompositeConfigurationSource<?> composite && depth < 5) {
            Object delegates = read(CompositeConfigurationSource.class, COMPOSITE_FIELD, composite);
            if (delegates instanceof Collection<?> list) {
                for (Object delegate : list) {
                    if (delegate instanceof ConfigurationSource<?>) {
                        collect(delegate, found, depth + 1);
                    }
                }
            }
        }
    }

    private static Object read(Class<?> declaringClass, String fieldName, Object target) {
        try {
            Field field = declaringClass.getDeclaredField(fieldName);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("can't read " + declaringClass.getName() + "." + fieldName + ": " + e, e);
        }
    }
}
