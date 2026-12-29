package com.growfin.datasync.dto.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(

        @NotBlank(message = "must not be empty")
        String username,

        @NotBlank(message = "must not be empty")
        String password) {
}
