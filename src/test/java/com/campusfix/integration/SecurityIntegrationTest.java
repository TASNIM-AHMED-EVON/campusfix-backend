package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Authentication and role-based access control through the real security filter chain. */
class SecurityIntegrationTest extends IntegrationTestBase {

    @Test
    void protectedEndpointsNeedALogin() throws Exception {
        get("/api/requests", null, 401);
        get("/api/users/me", null, 401);
        get("/api/categories", null, 401);
        get("/api/locations", null, 401);
        get("/api/notifications", null, 401);
        post("/api/requests", null, requestBody(1, "Block"), 401);
        delete("/api/requests/1", null, 401);
    }

    @Test
    void aBrokenTokenIsTreatedAsNoLogin() throws Exception {
        get("/api/users/me", "not-a-real-token", 401);
        get("/api/users/me", adminToken().substring(0, adminToken().length() - 3) + "abc", 401);
    }

    @Test
    void healthEndpointsArePublicAndReportTheDatabase() throws Exception {
        assertThat(get("/api/health", null, 200)).isNotEmpty();
        assertThat(get("/actuator/health", null, 200).get("status").asText()).isEqualTo("UP");
    }

    @Test
    void metricsAreNotExposedUnlessTheEndpointIsSwitchedOn() throws Exception {
        // The default configuration (production) exposes only health and info, so the metrics are not reachable
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/actuator/prometheus"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
        get("/actuator/env", null, 401);
    }

    @Test
    void registrationCreatesANormalUserAndRejectsBadOrDuplicateData() throws Exception {
        String email = unique("new") + "@integration.test";
        Map<String, Object> body = Map.of("name", "New User", "email", email, "password", PASSWORD);

        JsonNode created = post("/api/auth/register", null, body, 201);
        assertThat(created.get("role").asText()).isEqualTo("USER");
        assertThat(created.has("password")).isFalse();

        // The same email in another letter case is the same account
        post("/api/auth/register", null, Map.of("name", "Copy", "email", email.toUpperCase(), "password", PASSWORD), 409);
        post("/api/auth/register", null, Map.of("name", "X", "email", "not-an-email", "password", PASSWORD), 400);
        post("/api/auth/register", null, Map.of("name", "X", "email", unique("a") + "@integration.test", "password", "short"), 400);

        // The password is stored as a BCrypt hash, never as text
        String stored = jdbcTemplate.queryForObject("SELECT password FROM users WHERE email = ?", String.class, email);
        assertThat(stored).startsWith("$2").isNotEqualTo(PASSWORD);
    }

    @Test
    void loginChecksThePassword() throws Exception {
        TestUser user = registerUser("sam");

        JsonNode ok = post("/api/auth/login", null, Map.of("email", user.email(), "password", PASSWORD), 200);
        assertThat(ok.get("tokenType").asText()).isEqualTo("Bearer");
        assertThat(ok.get("role").asText()).isEqualTo("USER");

        post("/api/auth/login", null, Map.of("email", user.email(), "password", "WrongPassword1"), 401);
        post("/api/auth/login", null, Map.of("email", unique("nobody") + "@integration.test", "password", PASSWORD), 401);
        post("/api/auth/login", null, Map.of("email", user.email()), 400);
    }

    @Test
    void theFirstAdminIsCreatedOnStartupFromTheConfiguration() throws Exception {
        assertThat(get("/api/users/me", adminToken(), 200).get("role").asText()).isEqualTo("ADMIN");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email = ?", Long.class, ADMIN_EMAIL)).isEqualTo(1L);
    }

    @Test
    void eachRoleOnlyReachesItsOwnEndpoints() throws Exception {
        TestUser user = registerUser("sam");
        TestUser staff = createStaff("rafi");
        String admin = adminToken();

        for (String token : new String[] {user.token(), staff.token()}) {
            get("/api/users", token, 403);
            get("/api/staff", token, 403);
            get("/api/admin/database", token, 403);
            post("/api/locations", token, Map.of("building", unique("Block")), 403);
            put("/api/requests/1/assign", token, Map.of("staffId", 1), 403);
        }
        // Only maintenance staff can use the staff actions
        post("/api/requests/1/start", user.token(), null, 403);
        post("/api/requests/1/reject", user.token(), Map.of("reason", "x"), 403);

        // The admin can reach them
        assertThat(get("/api/users", admin, 200).size()).isGreaterThanOrEqualTo(3);
        assertThat(get("/api/admin/database", admin, 200).get("activeDatabase").asText()).isEqualTo("primary");
        assertThat(get("/api/staff", admin, 200).isArray()).isTrue();
    }

    @Test
    void notificationsBelongToTheirOwner() throws Exception {
        TestUser requester = registerUser("sam");
        long requestId = createRequest(requester.token(), seededCategoryId("NETWORK"), unique("Block")).get("id").asLong();
        long adminNotificationId = StreamSupport.stream(get("/api/notifications", adminToken(), 200).spliterator(), false)
                .filter(n -> n.get("requestId").asLong() == requestId)
                .findFirst().orElseThrow().get("id").asLong();

        put("/api/notifications/" + adminNotificationId + "/read", requester.token(), null, 403);
        assertThat(put("/api/notifications/" + adminNotificationId + "/read", adminToken(), null, 200)
                .get("read").asBoolean()).isTrue();
        put("/api/notifications/999999/read", adminToken(), null, 404);
    }
}
