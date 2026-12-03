package com.campusfix.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.campusfix.enums.RequestStatus;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void invalidStatusTransitionIsAConflict() {
        ResponseEntity<ErrorResponse> response = handler.handleInvalidStatusTransition(
                new InvalidStatusTransitionException(RequestStatus.SUBMITTED, "close"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().status()).isEqualTo(409);
        assertThat(response.getBody().message()).contains("SUBMITTED").contains("close");
    }

    @Test
    void invalidRequestDataIsABadRequest() {
        ResponseEntity<ErrorResponse> response = handler.handleInvalidRequest(
                new InvalidRequestException("Resolution notes are required to resolve a request"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).contains("Resolution notes");
    }
}
