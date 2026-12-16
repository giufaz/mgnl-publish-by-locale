package com.giufaz.magnolia.localepublishing.ui.activation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Helpers on an app's raw definition: named items come as a map or as a list, are read in either shape and changed in
 * the shape they were written in.
 */
final class RawDefinitions {

    private RawDefinitions() {
    }

    /** A named item of a collection; {@code value} is null when the item is not a map (e.g. {@code name:} alone). */
    record Named(String name, Map<String, Object> value) {
    }

    // A deep copy of maps and lists: YAML anchors share instances, so copy before changing anything
    @SuppressWarnings("unchecked")
    static <T> T deepCopy(T node) {
        if (node instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, value) -> copy.put(String.valueOf(key), deepCopy(value)));
            return (T) copy;
        }
        if (node instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            list.forEach(item -> copy.add(deepCopy(item)));
            return (T) copy;
        }
        return node;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> mapAt(Map<String, Object> parent, String key) {
        return parent != null && parent.get(key) instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    // The items of a collection written as a map or as a list with "name", in order; anything else: none
    @SuppressWarnings("unchecked")
    static List<Named> named(Object collection) {
        List<Named> items = new ArrayList<>();
        if (collection instanceof Map<?, ?> map) {
            map.forEach((name, value) -> items.add(new Named(String.valueOf(name),
                    value instanceof Map<?, ?> ? (Map<String, Object>) value : null)));
        } else if (collection instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map && map.get("name") != null) {
                    items.add(new Named(String.valueOf(map.get("name")), (Map<String, Object>) map));
                }
            }
        }
        return items;
    }

    static boolean hasNamed(Object collection, String name) {
        return named(collection).stream().anyMatch(item -> item.name().equals(name));
    }

    /**
     * Adds a named item to the collection under {@code parent.key}, right after the item {@code after} (at the end if
     * {@code after} is null or missing). The collection keeps its shape; a missing one is added as a map. Nothing is
     * added if an item has this name already.
     */
    @SuppressWarnings("unchecked")
    static void addNamed(Map<String, Object> parent, String key, String name, Map<String, Object> item, String after) {
        Object collection = parent.get(key);
        if (hasNamed(collection, name)) {
            return;
        }
        if (collection instanceof List<?>) {
            List<Object> list = (List<Object>) collection;
            Map<String, Object> withName = new LinkedHashMap<>();
            withName.put("name", name);
            withName.putAll(item);
            int position = list.size();
            for (int i = 0; i < list.size(); i++) {
                if (after != null && list.get(i) instanceof Map<?, ?> map && after.equals(String.valueOf(map.get("name")))) {
                    position = i + 1;
                }
            }
            list.add(position, withName);
        } else {
            // A map has no "insert at": rebuilt in the new order
            Map<String, Object> existing = collection instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
            Map<String, Object> reordered = new LinkedHashMap<>();
            existing.forEach((existingName, value) -> {
                reordered.put(existingName, value);
                if (existingName.equals(after)) {
                    reordered.put(name, item);
                }
            });
            reordered.putIfAbsent(name, item);
            parent.put(key, reordered);
        }
    }

    // Strings written as a list, as the values of a map, or as "a,b" (Map2Bean reads the three)
    static List<String> strings(Object node) {
        List<?> values = node instanceof List<?> list ? list
                : node instanceof Map<?, ?> map ? new ArrayList<>(map.values())
                        : node instanceof String string ? List.of(string.split(",")) : List.of();
        return values.stream().filter(Objects::nonNull).map(value -> String.valueOf(value).trim()).toList();
    }

    // true as YAML reads it: the boolean, or the text "true"
    static boolean isTrue(Object value) {
        return Boolean.TRUE.equals(value) || "true".equalsIgnoreCase(String.valueOf(value));
    }
}
