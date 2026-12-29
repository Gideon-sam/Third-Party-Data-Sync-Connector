package com.growfin.datasync.exception;

/** A retry would fail again, for example after 401 or 404. */
public class PermanentPartnerException extends RuntimeException {

    public PermanentPartnerException(String message) {
        super(message);
    }
}
