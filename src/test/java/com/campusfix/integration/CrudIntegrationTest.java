package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Create, read, update and delete for categories, locations, users and requests against real PostgreSQL.
 * The delete tests matter most: they prove that foreign keys really block deleting records that are in use,
 * and that the API turns that into a clear 409 answer instead of a server error.
 */
class CrudIntegrationTest extends IntegrationTestBase {

    private boolean listContains(JsonNode list, long id) {
        return StreamSupport.stream(list.spliterator(), false).anyMatch(item -> item.get("id").asLong() == id);
    }

    private Map<String, Object> category(String name, String description, Boolean active) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", description);
        if (active != null) {
            body.put("active", active);
        }
        return body;
    }

    private Map<String, Object> location(String building, String floor, String room) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("building", building);
        body.put("floor", floor);
        body.put("room", room);
        return body;
    }

    // ---------- categories ----------

    @Test
    void aCategoryCanBeCreatedReadUpdatedDeactivatedAndDeleted() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser("sam");
        String name = unique("hvac");

        // Create: the name is stored in upper case
        JsonNode created = post("/api/categories", admin, category(name, "Air conditioning", null), 201);
        long id = created.get("id").asLong();
        assertThat(created.get("name").asText()).isEqualTo(name.toUpperCase());
        assertThat(created.get("active").asBoolean()).isTrue();

        // The same name in another letter case is a duplicate
        post("/api/categories", admin, category(name.toUpperCase(), null, null), 409);

        // Read: any logged-in user
        assertThat(get("/api/categories/" + id, user.token(), 200).get("description").asText()).isEqualTo("Air conditioning");
        assertThat(listContains(get("/api/categories", user.token(), 200), id)).isTrue();
        get("/api/categories/999999", user.token(), 404);

        // Update and deactivate: an inactive category leaves the normal list but stays in the admin list
        JsonNode updated = put("/api/categories/" + id, admin, category(name, "Cooling faults", false), 200);
        assertThat(updated.get("description").asText()).isEqualTo("Cooling faults");
        assertThat(updated.get("active").asBoolean()).isFalse();
        assertThat(listContains(get("/api/categories", user.token(), 200), id)).isFalse();
        assertThat(listContains(get("/api/categories/all", admin, 200), id)).isTrue();
        post("/api/requests", user.token(), requestBody(id, unique("Block")), 404);

        // Delete
        delete("/api/categories/" + id, admin, 204);
        get("/api/categories/" + id, admin, 404);
    }

    @Test
    void aCategoryThatRequestsUseCannotBeDeletedUntilTheyAreGone() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser("sam");
        long categoryId = post("/api/categories", admin, category(unique("temp"), null, null), 201).get("id").asLong();
        long requestId = createRequest(user.token(), categoryId, unique("Block")).get("id").asLong();

        JsonNode refusal = delete("/api/categories/" + categoryId, admin, 409);

        assertThat(refusal.get("message").asText()).contains("Deactivate");
        get("/api/categories/" + categoryId, admin, 200);

        delete("/api/requests/" + requestId, admin, 204);
        delete("/api/categories/" + categoryId, admin, 204);
    }

    @Test
    void onlyAnAdminCanChangeCategories() throws Exception {
        TestUser user = registerUser("sam");
        TestUser staff = createStaff("rafi");
        long id = seededCategoryId("NETWORK");

        for (String token : new String[] {user.token(), staff.token()}) {
            post("/api/categories", token, category(unique("x"), null, null), 403);
            put("/api/categories/" + id, token, category("NETWORK", "hacked", null), 403);
            delete("/api/categories/" + id, token, 403);
        }
        post("/api/categories", null, category(unique("x"), null, null), 401);
        post("/api/categories", adminToken(), Map.of("description", "no name"), 400);
        assertThat(get("/api/categories/" + id, adminToken(), 200).get("description").asText()).isNotEqualTo("hacked");
    }

    // ---------- locations ----------

    @Test
    void aLocationCanBeCreatedReadUpdatedAndDeleted() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser("sam");
        String building = unique("Block");

        JsonNode created = post("/api/locations", admin, location(building, "1", "A1"), 201);
        long id = created.get("id").asLong();
        assertThat(created.get("building").asText()).isEqualTo(building);

        post("/api/locations", admin, location(building.toUpperCase(), "1", "a1"), 409);

        assertThat(listContains(get("/api/locations", user.token(), 200), id)).isTrue();
        assertThat(get("/api/locations/" + id, user.token(), 200).get("room").asText()).isEqualTo("A1");

        JsonNode updated = put("/api/locations/" + id, admin, location(building, "2", "B7"), 200);
        assertThat(updated.get("floor").asText()).isEqualTo("2");
        assertThat(updated.get("room").asText()).isEqualTo("B7");

        // Moving onto the values of another location is a duplicate
        long otherId = post("/api/locations", admin, location(building, "3", "C9"), 201).get("id").asLong();
        put("/api/locations/" + otherId, admin, location(building, "2", "B7"), 409);

        delete("/api/locations/" + id, admin, 204);
        delete("/api/locations/" + otherId, admin, 204);
        get("/api/locations/" + id, admin, 404);
    }

    @Test
    void aLocationThatARequestUsesCannotBeDeleted() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser("sam");
        String building = unique("Block");
        // Same floor and room as requestBody(), so the request reuses this location instead of creating a new one
        long locationId = post("/api/locations", admin, location(building, "2", "Room 5"), 201).get("id").asLong();
        long requestId = createRequest(user.token(), seededCategoryId("FURNITURE"), building).get("id").asLong();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM locations WHERE building = ?", Long.class, building)).isEqualTo(1L);
        delete("/api/locations/" + locationId, admin, 409);
        get("/api/locations/" + locationId, admin, 200);

        delete("/api/requests/" + requestId, admin, 204);
        delete("/api/locations/" + locationId, admin, 204);
    }

    @Test
    void aNormalUserCannotChangeLocations() throws Exception {
        TestUser user = registerUser("sam");

        post("/api/locations", user.token(), location(unique("Block"), "1", "A1"), 403);
        put("/api/locations/1", user.token(), location(unique("Block"), "1", "A1"), 403);
        delete("/api/locations/1", user.token(), 403);
        post("/api/locations", adminToken(), Map.of("floor", "1"), 400);
    }

    // ---------- users ----------

    @Test
    void anAdminCanCreateUpdateDisableAndDeleteAUser() throws Exception {
        String admin = adminToken();
        String email = unique("tania") + "@integration.test";
        Map<String, Object> body = Map.of("name", "Tania Akter", "email", email, "password", PASSWORD,
                "phone", "01800000000", "role", "MAINTENANCE");

        JsonNode created = post("/api/users", admin, body, 201);
        long id = created.get("id").asLong();
        assertThat(created.get("role").asText()).isEqualTo("MAINTENANCE");
        assertThat(created.has("password")).isFalse();
        post("/api/users", admin, body, 409);

        // The new account can log in with the chosen role
        String token = login(email, PASSWORD);
        assertThat(get("/api/users/me", token, 200).get("role").asText()).isEqualTo("MAINTENANCE");
        assertThat(get("/api/users/" + id, admin, 200).get("email").asText()).isEqualTo(email);

        // Update
        JsonNode updated = put("/api/users/" + id, admin,
                Map.of("name", "Tania A.", "phone", "01911111111", "role", "MAINTENANCE", "active", true), 200);
        assertThat(updated.get("name").asText()).isEqualTo("Tania A.");

        // A disabled account can no longer log in, and its existing token stops working
        put("/api/users/" + id, admin, Map.of("name", "Tania A.", "role", "MAINTENANCE", "active", false), 200);
        post("/api/auth/login", null, Map.of("email", email, "password", PASSWORD), 403);
        get("/api/users/me", token, 401);

        // An account without history can be deleted
        delete("/api/users/" + id, admin, 204);
        get("/api/users/" + id, admin, 404);
    }

    @Test
    void aUserWithRequestHistoryCannotBeDeleted() throws Exception {
        TestUser user = registerUser("sam");
        createRequest(user.token(), seededCategoryId("NETWORK"), unique("Block"));

        JsonNode refusal = delete("/api/users/" + user.id(), adminToken(), 409);

        assertThat(refusal.get("message").asText()).contains("Deactivate");
        get("/api/users/" + user.id(), adminToken(), 200);
    }

    @Test
    void anAdminCannotLockThemselvesOut() throws Exception {
        String admin = adminToken();
        long adminId = get("/api/users/me", admin, 200).get("id").asLong();

        put("/api/users/" + adminId, admin, Map.of("name", "Administrator", "role", "USER", "active", true), 400);
        put("/api/users/" + adminId, admin, Map.of("name", "Administrator", "role", "ADMIN", "active", false), 400);
        delete("/api/users/" + adminId, admin, 400);

        assertThat(get("/api/users/me", admin, 200).get("role").asText()).isEqualTo("ADMIN");
    }

    @Test
    void onlyAnAdminCanManageUsers() throws Exception {
        TestUser user = registerUser("sam");
        TestUser staff = createStaff("rafi");
        Map<String, Object> body = Map.of("name", "X", "email", unique("x") + "@integration.test",
                "password", PASSWORD, "role", "ADMIN");

        for (String token : new String[] {user.token(), staff.token()}) {
            get("/api/users", token, 403);
            get("/api/users/" + user.id(), token, 403);
            post("/api/users", token, body, 403);
            put("/api/users/" + user.id(), token, Map.of("name", "X", "role", "ADMIN", "active", true), 403);
            delete("/api/users/" + user.id(), token, 403);
        }
        post("/api/users", adminToken(), Map.of("name", "No role", "email", "a@b.test", "password", PASSWORD), 400);
    }

    // ---------- requests ----------

    @Test
    void theRequesterCanEditASubmittedRequestAndThePriorityAndRulesAreApplied() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser other = registerUser("eve");
        Map<String, Object> body = requestBody(seededCategoryId("FURNITURE"), unique("Block"));
        body.put("severity", "LOW");
        body.put("affectedPeople", 1);
        JsonNode created = post("/api/requests", requester.token(), body, 201);
        long id = created.get("id").asLong();

        // Move it to ELECTRICAL, a category that raises LOW to at least MEDIUM, and to a new location
        String newBuilding = unique("Annex");
        Map<String, Object> edit = requestBody(seededCategoryId("ELECTRICAL"), newBuilding);
        edit.put("title", "Sparks from the socket");
        edit.put("severity", "LOW");
        edit.put("affectedPeople", 400);
        JsonNode updated = put("/api/requests/" + id, requester.token(), edit, 200);

        assertThat(updated.get("title").asText()).isEqualTo("Sparks from the socket");
        assertThat(updated.get("categoryName").asText()).isEqualTo("ELECTRICAL");
        assertThat(updated.get("building").asText()).isEqualTo(newBuilding);
        assertThat(updated.get("severity").asText()).isEqualTo("MEDIUM");
        assertThat(updated.get("priorityScore").asInt()).isGreaterThan(created.get("priorityScore").asInt());
        assertThat(updated.get("status").asText()).isEqualTo("SUBMITTED");
        assertThat(get("/api/requests/" + id, requester.token(), 200).get("title").asText()).isEqualTo("Sparks from the socket");

        // Nobody else can edit it, not even an admin, and the data must stay valid
        put("/api/requests/" + id, other.token(), edit, 403);
        put("/api/requests/" + id, adminToken(), edit, 403);
        edit.put("description", "short");
        put("/api/requests/" + id, requester.token(), edit, 400);
        put("/api/requests/999999", requester.token(), requestBody(seededCategoryId("NETWORK"), unique("Block")), 404);
    }

    @Test
    void aRequestCannotBeEditedOrWithdrawnOnceItIsAssigned() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        String building = unique("Block");
        long id = createRequest(requester.token(), seededCategoryId("NETWORK"), building).get("id").asLong();
        put("/api/requests/" + id + "/assign", adminToken(), Map.of("staffId", staff.id()), 200);

        put("/api/requests/" + id, requester.token(), requestBody(seededCategoryId("NETWORK"), building), 409);
        delete("/api/requests/" + id, requester.token(), 409);

        assertThat(get("/api/requests/" + id, adminToken(), 200).get("status").asText()).isEqualTo("ASSIGNED");
    }

    @Test
    void theRequesterCanWithdrawASubmittedRequestAndItsRelatedRowsAreRemoved() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser other = registerUser("eve");
        long id = createRequest(requester.token(), seededCategoryId("PLUMBING"), unique("Block")).get("id").asLong();
        assertThat(countWhere("status_history", "request_id", id)).isPositive();
        assertThat(countWhere("notifications", "request_id", id)).isPositive();

        delete("/api/requests/" + id, other.token(), 403);
        delete("/api/requests/" + id, requester.token(), 204);

        get("/api/requests/" + id, adminToken(), 404);
        assertThat(countWhere("status_history", "request_id", id)).isZero();
        assertThat(countWhere("notifications", "request_id", id)).isZero();
        delete("/api/requests/" + id, requester.token(), 404);
    }

    @Test
    void anAdminCanDeleteAClosedRequestWithItsWholeHistory() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        long id = createRequest(requester.token(), seededCategoryId("NETWORK"), unique("Block")).get("id").asLong();
        put("/api/requests/" + id + "/assign", adminToken(), Map.of("staffId", staff.id()), 200);
        post("/api/requests/" + id + "/start", staff.token(), null, 200);
        post("/api/requests/" + id + "/resolve", staff.token(), Map.of("notes", "Fixed"), 200);
        post("/api/requests/" + id + "/confirm", requester.token(), null, 200);
        assertThat(countWhere("assignments", "request_id", id)).isEqualTo(1);

        delete("/api/requests/" + id, adminToken(), 204);

        get("/api/requests/" + id, adminToken(), 404);
        assertThat(countWhere("status_history", "request_id", id)).isZero();
        assertThat(countWhere("assignments", "request_id", id)).isZero();
        assertThat(countWhere("notifications", "request_id", id)).isZero();
        // The people involved are untouched
        get("/api/users/" + staff.id(), adminToken(), 200);
    }
}
