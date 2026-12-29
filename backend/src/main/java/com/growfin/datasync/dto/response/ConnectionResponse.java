package com.growfin.datasync.dto.response;

import java.time.Instant;

/** What we send back about a connection. */
public record ConnectionResponse(
        Long id,
        String name,
        String baseUrl,
        String resourcePath,
        String externalKeyField,
        int intervalMinutes,
        boolean active,
        Instant lastSyncAt) {
}
