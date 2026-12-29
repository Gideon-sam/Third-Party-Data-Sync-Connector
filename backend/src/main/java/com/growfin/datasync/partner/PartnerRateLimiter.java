package com.growfin.datasync.partner;

import com.growfin.datasync.exception.TemporaryPartnerException;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Keeps us under the partner's limit of 60 calls a minute. */
@Component
public class PartnerRateLimiter {

    private final RateLimiter rateLimiter;

    public PartnerRateLimiter(@Value("${partner.call-gap-ms}") long gapMillis) {
        RateLimiterConfig config = RateLimiterConfig.custom()
                .limitForPeriod(1)                                  // 1 call
                .limitRefreshPeriod(Duration.ofMillis(gapMillis))   // every 1.1 seconds
                .timeoutDuration(Duration.ofSeconds(30))            // wait at most 30 seconds
                .build();
        this.rateLimiter = RateLimiter.of("partner", config);
    }

    /** Waits until we may call the partner. */
    public void waitForTurn() {
        if (!rateLimiter.acquirePermission()) {
            throw new TemporaryPartnerException("Waited too long to call the partner");
        }
    }
}
