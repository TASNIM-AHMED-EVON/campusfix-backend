package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** The whole request lifecycle through the real API and a real PostgreSQL database. */
class RequestLifecycleIntegrationTest extends IntegrationTestBase {

    private boolean hasNotification(String token, long requestId, String title) throws Exception {
        return StreamSupport.stream(get("/api/notifications", token, 200).spliterator(), false)
                .anyMatch(n -> n.get("requestId").asLong() == requestId && title.equals(n.get("title").asText()));
    }

    private JsonNode assign(long requestId, long staffId) throws Exception {
        return put("/api/requests/" + requestId + "/assign", adminToken(), Map.of("staffId", staffId), 200);
    }

    @Test
    void aRequestTravelsFromSubmittedToClosedAndLeavesAFullTrail() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");

        // 1. The requester reports a problem
        JsonNode created = createRequest(requester.token(), seededCategoryId("NETWORK"), unique("Block"));
        long id = created.get("id").asLong();
        assertThat(created.get("status").asText()).isEqualTo("SUBMITTED");
        assertThat(created.get("requesterId").asLong()).isEqualTo(requester.id());
        assertThat(created.get("priorityLevel").asText()).isNotBlank();
        assertThat(hasNotification(adminToken(), id, "New maintenance request")).isTrue();

        // 2. The admin assigns it to the staff member
        JsonNode assigned = assign(id, staff.id());
        assertThat(assigned.get("status").asText()).isEqualTo("ASSIGNED");
        assertThat(assigned.get("assignedStaffId").asLong()).isEqualTo(staff.id());
        assertThat(hasNotification(staff.token(), id, "New assignment")).isTrue();
        assertThat(hasNotification(requester.token(), id, "Request assigned")).isTrue();

        // 3. The staff member starts and resolves it
        JsonNode started = post("/api/requests/" + id + "/start", staff.token(), null, 200);
        assertThat(started.get("status").asText()).isEqualTo("IN_PROGRESS");

        JsonNode resolved = post("/api/requests/" + id + "/resolve", staff.token(),
                Map.of("notes", "Replaced the access point"), 200);
        assertThat(resolved.get("status").asText()).isEqualTo("RESOLVED");
        assertThat(resolved.get("resolutionNotes").asText()).isEqualTo("Replaced the access point");
        assertThat(hasNotification(requester.token(), id, "Request resolved")).isTrue();

        // 4. The requester confirms, which closes it
        JsonNode closed = post("/api/requests/" + id + "/confirm", requester.token(), null, 200);
        assertThat(closed.get("status").asText()).isEqualTo("CLOSED");
        assertThat(closed.get("closedAt").isNull()).isFalse();
        assertThat(hasNotification(staff.token(), id, "Request closed")).isTrue();

        // The trail in the database: one history row per change, and the assignment was accepted
        assertThat(countWhere("status_history", "request_id", id)).isEqualTo(5);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT accepted_at IS NOT NULL FROM assignments WHERE request_id = ?", Boolean.class, id)).isTrue();

        // Each role sees the request in its own list
        assertThat(get("/api/requests?status=CLOSED", requester.token(), 200)).hasSize(1);
        assertThat(get("/api/requests", staff.token(), 200)).hasSize(1);
    }

    @Test
    void aRejectedRequestGoesBackToTheAdminAndCanBeReassigned() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser first = createStaff("rafi");
        TestUser second = createStaff("tania");
        long id = createRequest(requester.token(), seededCategoryId("PLUMBING"), unique("Block")).get("id").asLong();

        assign(id, first.id());
        JsonNode rejected = post("/api/requests/" + id + "/reject", first.token(), Map.of("reason", "Not my area"), 200);

        assertThat(rejected.get("status").asText()).isEqualTo("SUBMITTED");
        assertThat(rejected.get("assignedStaffId").isNull()).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT rejection_reason FROM assignments WHERE request_id = ?", String.class, id))
                .isEqualTo("Not my area");
        assertThat(hasNotification(adminToken(), id, "Request needs reassignment")).isTrue();

        assertThat(assign(id, second.id()).get("assignedStaffName").asText()).contains("tania");
        assertThat(countWhere("assignments", "request_id", id)).isEqualTo(2);
    }

    @Test
    void aRequesterWhoIsNotSatisfiedSendsTheRequestBackToTheAdmin() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        long id = createRequest(requester.token(), seededCategoryId("ELECTRICAL"), unique("Block")).get("id").asLong();
        assign(id, staff.id());
        post("/api/requests/" + id + "/start", staff.token(), null, 200);
        post("/api/requests/" + id + "/resolve", staff.token(), Map.of("notes", "Changed the bulb"), 200);

        JsonNode reopened = post("/api/requests/" + id + "/reopen", requester.token(), null, 200);

        assertThat(reopened.get("status").asText()).isEqualTo("SUBMITTED");
        assertThat(reopened.get("assignedStaffId").isNull()).isTrue();
        // What the staff member tried stays visible to the admin
        assertThat(reopened.get("resolutionNotes").asText()).isEqualTo("Changed the bulb");
    }

    @Test
    void theWrongPeopleAndTheWrongOrderAreRefused() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser other = registerUser("eve");
        TestUser staff = createStaff("rafi");
        TestUser otherStaff = createStaff("tania");
        long id = createRequest(requester.token(), seededCategoryId("FURNITURE"), unique("Block")).get("id").asLong();

        // Only an admin can assign, and only to active maintenance staff
        put("/api/requests/" + id + "/assign", requester.token(), Map.of("staffId", staff.id()), 403);
        put("/api/requests/" + id + "/assign", adminToken(), Map.of("staffId", other.id()), 400);
        put("/api/requests/" + id + "/assign", adminToken(), Map.of("staffId", 999999), 404);

        // Only maintenance staff start work
        post("/api/requests/" + id + "/start", requester.token(), null, 403);

        // Confirming before the work is done is a conflict, not a success
        post("/api/requests/" + id + "/confirm", requester.token(), null, 409);

        // Another user can neither see nor confirm somebody else's request
        get("/api/requests/" + id, other.token(), 403);
        post("/api/requests/" + id + "/confirm", other.token(), null, 403);

        // Only the assigned staff member can work on it
        assign(id, staff.id());
        post("/api/requests/" + id + "/start", otherStaff.token(), null, 403);
        get("/api/requests/" + id, otherStaff.token(), 403);
        get("/api/requests/" + id, staff.token(), 200);

        // The request is unchanged by all the refused attempts
        assertThat(get("/api/requests/" + id, adminToken(), 200).get("status").asText()).isEqualTo("ASSIGNED");
    }

    @Test
    void creatingARequestWithInvalidDataIsRejectedAndSavesNothing() throws Exception {
        TestUser requester = registerUser("sam");
        Map<String, Object> body = requestBody(seededCategoryId("NETWORK"), unique("Block"));
        body.put("description", "short");

        post("/api/requests", requester.token(), body, 400);
        body.put("description", "A long enough description of the problem");
        body.put("categoryId", 999999);
        post("/api/requests", requester.token(), body, 404);

        assertThat(get("/api/requests", requester.token(), 200)).isEmpty();
    }
}
