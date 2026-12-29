package com.growfin.datasync.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** All rows of the mapping editor. They are saved together. */
public record MappingListRequest(

                @NotEmpty(message = "must not be empty") List<@Valid @NotNull(message = "must not be empty") MappingRequest> mappings) {
}

/*
 * {
 * "mappings": [
 * {"externalField": "id", "localField": "external_id", "transform": "none"},
 * {"externalField": "email", "localField": "email", "transform": "lower"},
 * {"externalField": "address.city", "localField": "city", "transform": "trim"}
 * ]
 * }
 */