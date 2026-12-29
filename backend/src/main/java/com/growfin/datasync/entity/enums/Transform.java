package com.growfin.datasync.entity.enums;

import com.fasterxml.jackson.annotation.JsonProperty;

/** How a partner value is changed before we save it. */
// all transformations are done in FieldMapper
public enum Transform {
    @JsonProperty("none")
    NONE,
    @JsonProperty("trim")
    TRIM,
    @JsonProperty("lower")
    LOWER,
    @JsonProperty("to_number")
    TO_NUMBER,
    @JsonProperty("to_date")
    TO_DATE
}
