package com.growfin.datasync.exception;

/** The partner may work again soon, for example after a timeout, 429 or 500. Worth a retry. */
public class TemporaryPartnerException extends RuntimeException {

    /** How long the partner asked us to wait. 0 = it did not say. */
    private final int waitSeconds;

    public TemporaryPartnerException(String message) {
        this(message, 0);
    }

    public TemporaryPartnerException(String message, int waitSeconds) {
        super(message);
        this.waitSeconds = waitSeconds;
    }

    public int getWaitSeconds() {
        return waitSeconds;
    }
}
