package com.growfin.datasync.exception;

import java.util.Map;

/**
 * The one JSON shape for every API error. fieldErrors is empty when no single
 * field is wrong.
 */
public record ErrorResponse(
        int status,
        String message,
        Map<String, String> fieldErrors) {
}

// "baseUrl", "Invalid URL",
// "name", "Name cannot be empty"
// field name : error response