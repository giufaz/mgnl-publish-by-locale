package com.giufaz.magnolia.localepublishing.model;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The JSON of {@code mgnl:pbl-state}, stamped by each publication by locale:
 * how the node was, and the status of each
 * locale. The same text is on the author node, in the merged version and on the
 * public node.
 *
 * @param locales a locale that is not in the map is served
 */
public record PublicationStamp(NodeFacts node, Map<String, ActivationStatus> locales) {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .configure(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL, true);

    private static final DateTimeFormatter MILLIS = DateTimeFormatter
            .ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    /**
     * @param parent   identifier of the parent, to tell a move or a rename
     * @param modified the {@code mgnl:lastModified} of the merged version, ISO-8601
     *                 with milliseconds, UTC
     */
    public record NodeFacts(String id, String parent, String name, String modified) {

        /**
         * The modification date; null if it is not a date. Jackrabbit may write it with
         * an offset instead of Z.
         */
        public Instant modifiedAt() {
            if (modified == null) {
                return null;
            }
            try {
                return OffsetDateTime.parse(modified).toInstant();
            } catch (DateTimeParseException e) {
                return null;
            }
        }
    }

    public PublicationStamp {
        locales = locales == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(locales));
    }

    /** @param statuses in the order of the site's locales */
    public static PublicationStamp of(String id, String parent, String name, Instant modified,
            Map<String, ActivationStatus> statuses) {
        return new PublicationStamp(new NodeFacts(id, parent, name, modified == null ? null : MILLIS.format(modified)),
                statuses);
    }

    /** @return null if the text is not a stamp */
    public static PublicationStamp parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            PublicationStamp stamp = MAPPER.readValue(json, PublicationStamp.class);
            return stamp.node() == null ? null : stamp;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write the publication stamp", e);
        }
    }

    public Set<String> notPublished() {
        Set<String> notPublished = new LinkedHashSet<>();
        locales.forEach((locale, status) -> {
            if (status == ActivationStatus.NOT_PUBLISHED) {
                notPublished.add(locale);
            }
        });
        return notPublished;
    }

    /**
     * Whether some locale is modified or not published: Magnolia's own status must
     * then stay "modified".
     */
    public boolean anyBehind() {
        return locales.values().stream().anyMatch(status -> status != ActivationStatus.PUBLISHED);
    }
}
