package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** The many-to-many link between maintenance staff and categories, checked in the real database. */
class StaffSpecialtiesIntegrationTest extends IntegrationTestBase {

    private List<String> names(JsonNode categories) {
        return StreamSupport.stream(categories.spliterator(), false).map(c -> c.get("name").asText()).toList();
    }

    private boolean staffListContains(String url, long staffId) throws Exception {
        return StreamSupport.stream(get(url, adminToken(), 200).spliterator(), false)
                .anyMatch(staff -> staff.get("id").asLong() == staffId);
    }

    private JsonNode setSpecialties(long staffId, Object... categoryIds) throws Exception {
        return put("/api/staff/" + staffId + "/specialties", adminToken(), Map.of("categoryIds", List.of(categoryIds)), 200);
    }

    @Test
    void aStaffMemberStartsWithNoSpecialtiesAndTheSetCanBeReplaced() throws Exception {
        TestUser staff = createStaff("rafi");
        long network = seededCategoryId("NETWORK");
        long plumbing = seededCategoryId("PLUMBING");
        long electrical = seededCategoryId("ELECTRICAL");
        assertThat(get("/api/staff/" + staff.id() + "/specialties", adminToken(), 200)).isEmpty();

        // Set two specialties: the response lists them alphabetically
        JsonNode two = setSpecialties(staff.id(), plumbing, network);
        assertThat(names(two.get("specialties"))).containsExactly("NETWORK", "PLUMBING");
        assertThat(countWhere("staff_specialties", "staff_id", staff.id())).isEqualTo(2);
        assertThat(names(get("/api/staff/" + staff.id() + "/specialties", adminToken(), 200)))
                .containsExactly("NETWORK", "PLUMBING");

        // Replace them with a different one: the old links are gone
        setSpecialties(staff.id(), electrical);
        assertThat(countWhere("staff_specialties", "staff_id", staff.id())).isEqualTo(1);
        assertThat(names(get("/api/staff/" + staff.id() + "/specialties", adminToken(), 200))).containsExactly("ELECTRICAL");

        // The same category twice is stored once
        setSpecialties(staff.id(), network, network);
        assertThat(countWhere("staff_specialties", "staff_id", staff.id())).isEqualTo(1);

        // An empty list clears everything
        setSpecialties(staff.id());
        assertThat(countWhere("staff_specialties", "staff_id", staff.id())).isZero();
    }

    @Test
    void theStaffListCanBeFilteredByCategory() throws Exception {
        TestUser networkExpert = createStaff("net");
        TestUser plumber = createStaff("pipe");
        long network = seededCategoryId("NETWORK");
        long plumbing = seededCategoryId("PLUMBING");
        setSpecialties(networkExpert.id(), network);
        setSpecialties(plumber.id(), plumbing);

        assertThat(staffListContains("/api/staff?categoryId=" + network, networkExpert.id())).isTrue();
        assertThat(staffListContains("/api/staff?categoryId=" + network, plumber.id())).isFalse();
        assertThat(staffListContains("/api/staff?categoryId=" + plumbing, plumber.id())).isTrue();
        // Without a filter everybody is listed, each with their own specialties
        assertThat(staffListContains("/api/staff", networkExpert.id())).isTrue();
        assertThat(staffListContains("/api/staff", plumber.id())).isTrue();
        for (JsonNode staff : get("/api/staff", adminToken(), 200)) {
            if (staff.get("id").asLong() == plumber.id()) {
                assertThat(names(staff.get("specialties"))).containsExactly("PLUMBING");
            }
        }
    }

    @Test
    void anUnknownCategoryOrANonStaffUserIsRefusedAndNothingChanges() throws Exception {
        TestUser staff = createStaff("rafi");
        TestUser normalUser = registerUser("sam");
        long network = seededCategoryId("NETWORK");
        setSpecialties(staff.id(), network);

        put("/api/staff/" + staff.id() + "/specialties", adminToken(), Map.of("categoryIds", List.of(network, 999999)), 404);
        assertThat(names(get("/api/staff/" + staff.id() + "/specialties", adminToken(), 200))).containsExactly("NETWORK");

        put("/api/staff/" + normalUser.id() + "/specialties", adminToken(), Map.of("categoryIds", List.of(network)), 400);
        put("/api/staff/999999/specialties", adminToken(), Map.of("categoryIds", List.of(network)), 404);
        put("/api/staff/" + staff.id() + "/specialties", adminToken(), Map.of(), 400);
    }

    @Test
    void onlyAnAdminCanSeeOrChangeSpecialties() throws Exception {
        TestUser staff = createStaff("rafi");
        TestUser user = registerUser("sam");
        long network = seededCategoryId("NETWORK");

        for (String token : new String[] {staff.token(), user.token()}) {
            put("/api/staff/" + staff.id() + "/specialties", token, Map.of("categoryIds", List.of(network)), 403);
            get("/api/staff/" + staff.id() + "/specialties", token, 403);
            get("/api/staff", token, 403);
        }
        get("/api/staff", null, 401);
        assertThat(countWhere("staff_specialties", "staff_id", staff.id())).isZero();
    }

    @Test
    void deletingACategoryRemovesItsLinksButKeepsTheStaff() throws Exception {
        TestUser staff = createStaff("rafi");
        long network = seededCategoryId("NETWORK");
        long temp = post("/api/categories", adminToken(), Map.of("name", unique("temp")), 201).get("id").asLong();
        setSpecialties(staff.id(), network, temp);
        assertThat(countWhere("staff_specialties", "category_id", temp)).isEqualTo(1);

        delete("/api/categories/" + temp, adminToken(), 204);

        assertThat(countWhere("staff_specialties", "category_id", temp)).isZero();
        assertThat(names(get("/api/staff/" + staff.id() + "/specialties", adminToken(), 200))).containsExactly("NETWORK");
    }

    @Test
    void deletingAStaffMemberRemovesTheirLinksButKeepsTheCategories() throws Exception {
        TestUser staff = createStaff("rafi");
        long network = seededCategoryId("NETWORK");
        setSpecialties(staff.id(), network);

        delete("/api/users/" + staff.id(), adminToken(), 204);

        assertThat(countWhere("staff_specialties", "staff_id", staff.id())).isZero();
        get("/api/categories/" + network, adminToken(), 200);
    }

    @Test
    void movingStaffToAnotherRoleClearsTheirSpecialties() throws Exception {
        TestUser staff = createStaff("rafi");
        setSpecialties(staff.id(), seededCategoryId("NETWORK"), seededCategoryId("PLUMBING"));
        assertThat(countWhere("staff_specialties", "staff_id", staff.id())).isEqualTo(2);

        put("/api/users/" + staff.id(), adminToken(), Map.of("name", "Rafi", "role", "USER", "active", true), 200);

        assertThat(countWhere("staff_specialties", "staff_id", staff.id())).isZero();
    }
}
