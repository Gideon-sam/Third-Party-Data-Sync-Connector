package com.growfin.datasync.exception;

public class InvalidMappingException extends RuntimeException {

    public InvalidMappingException(String message) {
        super(message);
    }
}

/*
 * {
 * "externalField": "id",
 * "localField": "name",
 * "transform": "none"
 * }
 */

// but it needs external_id -> so errr