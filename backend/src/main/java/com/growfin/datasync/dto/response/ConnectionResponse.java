package com.growfin.datasync.dto.response;

import java.time.Instant;

/** What we send back about a connection. lastRun is null if it never had a sync. */
public record ConnectionResponse(
        Long id,
        String name,
        String baseUrl,
        String resourcePath,
        String externalKeyField,
        int intervalMinutes,
        boolean active,
        Instant lastSyncAt,
        RunResponse lastRun) {
}
