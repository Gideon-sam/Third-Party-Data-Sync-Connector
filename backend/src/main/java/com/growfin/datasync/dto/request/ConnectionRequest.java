package com.growfin.datasync.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** What the user sends to add or edit a connection. */
public record ConnectionRequest(

                @NotBlank(message = "must not be empty") @Size(max = 100, message = "must be at most 100 characters") String name,

                @NotBlank(message = "must not be empty") @Size(max = 255, message = "must be at most 255 characters") String baseUrl,

                @NotBlank(message = "must not be empty") @Size(max = 255, message = "must be at most 255 characters") String resourcePath,

                @NotBlank(message = "must not be empty") @Size(max = 255, message = "must be at most 255 characters") String externalKeyField,

                @Min(value = 5, message = "must be at least 5") int intervalMinutes,

                boolean active) {
}
