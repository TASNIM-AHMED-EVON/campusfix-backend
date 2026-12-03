package com.campusfix.exception;

/** Thrown when a requested record (request, category, ...) does not exist. Answered with HTTP 404. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
