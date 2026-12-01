package com.campusfix.exception;

import java.time.Instant;

/** Consistent JSON error body returned by every endpoint. */
public record ErrorResponse(int status, String error, String message, Instant timestamp) {
}
