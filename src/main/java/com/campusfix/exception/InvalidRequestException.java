package com.campusfix.exception;

/** Thrown when a business rule rejects the data supplied for an operation (answered with HTTP 400). */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
