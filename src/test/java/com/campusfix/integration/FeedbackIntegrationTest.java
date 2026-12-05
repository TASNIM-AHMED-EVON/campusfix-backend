package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import com.fasterxml.jackson.databind.JsonNode;

/** Star ratings after a request is closed, against real PostgreSQL. */
class FeedbackIntegrationTest extends IntegrationTestBase {

    @Test
    void theRequesterRatesAClosedRequestAndEveryoneInvolvedCanSeeIt() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        TestUser stranger = registerUser("eve");
        long id = createClosedRequest(requester, staff, "NETWORK");
        String url = "/api/requests/" + id + "/feedback";

        // Nothing yet: 204 No Content, not an error
        get(url, requester.token(), 204);

        JsonNode created = post(url, requester.token(), Map.of("rating", 5, "comment", "  Quick and tidy  "), 201);
        assertThat(created.get("rating").asInt()).isEqualTo(5);
        assertThat(created.get("comment").asText()).isEqualTo("Quick and tidy");
        assertThat(created.get("requestId").asLong()).isEqualTo(id);

        // The requester, the admin and the staff member who did the work can read it
        for (String token : new String[] {requester.token(), adminToken(), staff.token()}) {
            assertThat(get(url, token, 200).get("rating").asInt()).isEqualTo(5);
        }
        // Someone with no connection to the request cannot
        get(url, stranger.token(), 403);
        get("/api/requests/999999/feedback", adminToken(), 404);
        get(url, null, 401);
    }

    @Test
    void aRequestMustBeClosedBeforeItCanBeRated() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        long id = createRequest(requester.token(), seededCategoryId("PLUMBING"), unique("Block")).get("id").asLong();
        String url = "/api/requests/" + id + "/feedback";
        Map<String, Object> body = Map.of("rating", 4);

        post(url, requester.token(), body, 409);
        put("/api/requests/" + id + "/assign", adminToken(), Map.of("staffId", staff.id()), 200);
        post(url, requester.token(), body, 409);
        post("/api/requests/" + id + "/start", staff.token(), null, 200);
        post("/api/requests/" + id + "/resolve", staff.token(), Map.of("notes", "Fixed"), 200);
        // Resolved is not enough: the requester must confirm first
        post(url, requester.token(), body, 409);

        post("/api/requests/" + id + "/confirm", requester.token(), null, 200);
        post(url, requester.token(), body, 201);
    }

    @Test
    void onlyTheRequesterCanRateAndOnlyOnce() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        TestUser stranger = registerUser("eve");
        long id = createClosedRequest(requester, staff, "ELECTRICAL");
        String url = "/api/requests/" + id + "/feedback";
        Map<String, Object> body = Map.of("rating", 3, "comment", "Okay");

        post(url, stranger.token(), body, 403);
        post(url, staff.token(), body, 403);
        post(url, adminToken(), body, 403);
        post(url, null, body, 401);
        assertThat(countWhere("feedback", "request_id", id)).isZero();

        post(url, requester.token(), body, 201);
        JsonNode second = post(url, requester.token(), Map.of("rating", 1), 409);
        assertThat(second.get("message").asText()).contains("already");

        assertThat(countWhere("feedback", "request_id", id)).isEqualTo(1);
        assertThat(get(url, requester.token(), 200).get("rating").asInt()).isEqualTo(3);
    }

    @Test
    void invalidRatingsAreRejectedAndNothingIsStored() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        long id = createClosedRequest(requester, staff, "FURNITURE");
        String url = "/api/requests/" + id + "/feedback";

        post(url, requester.token(), Map.of("rating", 0), 400);
        post(url, requester.token(), Map.of("rating", 6), 400);
        post(url, requester.token(), Map.of("comment", "no stars"), 400);
        post(url, requester.token(), Map.of("rating", 4, "comment", "x".repeat(501)), 400);
        post("/api/requests/999999/feedback", requester.token(), Map.of("rating", 4), 404);

        assertThat(countWhere("feedback", "request_id", id)).isZero();
    }

    @Test
    void theDatabaseItselfProtectsTheRules() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        long id = createClosedRequest(requester, staff, "NETWORK");

        // The CHECK constraint refuses ratings outside 1-5 even if the application were bypassed
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO feedback (request_id, user_id, rating) VALUES (?, ?, 9)", id, requester.id()))
                .isInstanceOf(DataIntegrityViolationException.class);

        // The UNIQUE constraint allows one feedback per request
        jdbcTemplate.update("INSERT INTO feedback (request_id, user_id, rating) VALUES (?, ?, 4)", id, requester.id());
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO feedback (request_id, user_id, rating) VALUES (?, ?, 5)", id, requester.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingARequestAlsoDeletesItsFeedback() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        long id = createClosedRequest(requester, staff, "PLUMBING");
        post("/api/requests/" + id + "/feedback", requester.token(), Map.of("rating", 2), 201);
        assertThat(countWhere("feedback", "request_id", id)).isEqualTo(1);

        delete("/api/requests/" + id, adminToken(), 204);

        assertThat(countWhere("feedback", "request_id", id)).isZero();
        get("/api/requests/" + id + "/feedback", adminToken(), 404);
    }
}
