package com.growfin.datasync.partner;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.growfin.datasync.exception.TemporaryPartnerException;
import org.junit.jupiter.api.Test;

/** Uses 1 call every 200 ms instead of 1100 ms, so the tests are fast. */
class PartnerRateLimiterTest {

    private final PartnerRateLimiter rateLimiter = new PartnerRateLimiter(200);

    @Test
    void threeWorkersShareTheSameLimit() throws Exception {
        // given: 3 workers, each makes 2 calls
        Runnable work = () -> {
            rateLimiter.waitForTurn();
            rateLimiter.waitForTurn();
        };
        Thread worker1 = new Thread(work);
        Thread worker2 = new Thread(work);
        Thread worker3 = new Thread(work);
        long start = System.currentTimeMillis();

        // when
        worker1.start();
        worker2.start();
        worker3.start();
        worker1.join();
        worker2.join();
        worker3.join();

        // then: 6 calls need at least 4 full waits of 200 ms
        long time = System.currentTimeMillis() - start;
        assertTrue(time >= 780);
    }

    @Test
    void stoppedWorkerDoesNotCallThePartner() {
        // given: the app is stopping
        rateLimiter.waitForTurn();
        Thread.currentThread().interrupt();

        // when, then
        assertThrows(TemporaryPartnerException.class, () -> rateLimiter.waitForTurn());
        assertTrue(Thread.interrupted()); // clears the stop signal for the next test
    }
}
