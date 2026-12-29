package com.growfin.datasync.exception;

/** The partner may work again soon, for example after a timeout, 429 or 500. Worth a retry. */
public class TemporaryPartnerException extends RuntimeException {

    public TemporaryPartnerException(String message) {
        super(message);
    }
}
