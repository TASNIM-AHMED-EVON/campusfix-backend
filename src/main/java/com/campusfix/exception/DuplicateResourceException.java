package com.campusfix.exception;

/** Thrown when a create or update would duplicate a unique value (category name, location). Answered with HTTP 409. */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
