package com.campusfix.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.jsonwebtoken.security.WeakKeyException;

class JwtServiceTest {

    private static final String SECRET = "campusfix-test-secret-key-with-more-than-32-chars";
    private static final String OTHER_SECRET = "a-completely-different-secret-key-for-testing!!";
    private static final long ONE_HOUR_MS = 3_600_000L;
    private static final Instant ISSUED_AT = Instant.parse("2026-11-26T08:00:00Z");

    private JwtService serviceAt(String secret, Instant now) {
        return new JwtService(secret, ONE_HOUR_MS, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void tokenStoresTheEmailAsSubject() {
        JwtService service = serviceAt(SECRET, ISSUED_AT);

        String token = service.generateToken("sam@campus.edu", "USER");

        assertThat(service.extractEmail(token)).isEqualTo("sam@campus.edu");
    }

    @Test
    void freshTokenIsValid() {
        JwtService service = serviceAt(SECRET, ISSUED_AT);

        assertThat(service.isTokenValid(service.generateToken("sam@campus.edu", "USER"))).isTrue();
    }

    @Test
    void tokenIsStillValidJustBeforeItExpires() {
        String token = serviceAt(SECRET, ISSUED_AT).generateToken("sam@campus.edu", "USER");

        JwtService later = serviceAt(SECRET, ISSUED_AT.plus(Duration.ofMinutes(59)));

        assertThat(later.isTokenValid(token)).isTrue();
    }

    @Test
    void tokenIsInvalidAfterItExpires() {
        String token = serviceAt(SECRET, ISSUED_AT).generateToken("sam@campus.edu", "USER");

        JwtService later = serviceAt(SECRET, ISSUED_AT.plus(Duration.ofMinutes(61)));

        assertThat(later.isTokenValid(token)).isFalse();
    }

    @Test
    void tokenSignedWithAnotherSecretIsInvalid() {
        String foreignToken = serviceAt(OTHER_SECRET, ISSUED_AT).generateToken("sam@campus.edu", "ADMIN");

        assertThat(serviceAt(SECRET, ISSUED_AT).isTokenValid(foreignToken)).isFalse();
    }

    @Test
    void tokenWithForgedPayloadIsInvalid() {
        JwtService service = serviceAt(SECRET, ISSUED_AT);
        String[] parts = service.generateToken("sam@campus.edu", "USER").split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"admin@campus.edu\",\"role\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));

        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThat(service.isTokenValid(forged)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-a-jwt", "a.b.c"})
    void malformedTokensAreInvalid(String token) {
        assertThat(serviceAt(SECRET, ISSUED_AT).isTokenValid(token)).isFalse();
    }

    @Test
    void secretShorterThan32CharactersIsRejectedAtStartup() {
        assertThatThrownBy(() -> serviceAt("too-short", ISSUED_AT))
                .isInstanceOf(WeakKeyException.class);
    }
}
