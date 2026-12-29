package com.growfin.datasync.exception;

/** One field of the connection breaks a rule, such as a host that is not allowed. */
public class InvalidConnectionException extends RuntimeException {

    private final String field;

    public InvalidConnectionException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
