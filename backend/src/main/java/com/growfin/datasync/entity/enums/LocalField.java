package com.growfin.datasync.entity.enums;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Our own fields that a partner field can be mapped to. */
public enum LocalField {
    @JsonProperty("external_id")
    EXTERNAL_ID,
    @JsonProperty("name")
    NAME,
    @JsonProperty("email")
    EMAIL,
    @JsonProperty("city")
    CITY,
    @JsonProperty("company")
    COMPANY,
    @JsonProperty("amount")
    AMOUNT,
    @JsonProperty("joined_on")
    JOINED_ON
}
