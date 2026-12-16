package com.giufaz.magnolia.localepublishing.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Possible Publishing states */
public enum ActivationStatus {
    @JsonProperty("published")
    PUBLISHED,

    @JsonProperty("modified")
    MODIFIED,

    @JsonProperty("notPublished")
    NOT_PUBLISHED
}
