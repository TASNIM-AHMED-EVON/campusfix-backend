package com.campusfix.exception;

/** Thrown when a record cannot be deleted because other records still refer to it. Answered with HTTP 409. */
public class ResourceInUseException extends RuntimeException {

    public ResourceInUseException(String message) {
        super(message);
    }
}
