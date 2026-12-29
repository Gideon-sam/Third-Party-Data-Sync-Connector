package com.growfin.datasync.dto.request;

import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.Transform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** One row of the mapping editor: partner field -> our field. */
public record MappingRequest(

                @NotBlank(message = "must not be empty") @Size(max = 255, message = "must be at most 255 characters") String externalField,

                @NotNull(message = "must not be empty") LocalField localField,

                @NotNull(message = "must not be empty") Transform transform) {
}

/*
 * [
 * {
 * "externalField": "id",
 * "localField": "external_id",
 * "transform": "none"
 * },
 */
