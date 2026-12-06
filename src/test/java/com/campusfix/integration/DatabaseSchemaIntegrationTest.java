package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Checks what the Flyway migrations built in the real PostgreSQL database. */
class DatabaseSchemaIntegrationTest extends IntegrationTestBase {

    @Test
    void everyMigrationWasApplied() {
        List<String> versions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class);

        assertThat(versions).contains("1", "2", "3", "4", "5");
    }

    @Test
    void everyTableExists() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class);

        assertThat(tables).contains("roles", "users", "categories", "locations", "service_requests",
                "assignments", "status_history", "notifications", "staff_specialties", "feedback");
    }

    @Test
    void theSeedDataIsThere() {
        assertThat(jdbcTemplate.queryForList("SELECT name FROM roles", String.class))
                .containsExactlyInAnyOrder("USER", "MAINTENANCE", "ADMIN");
        assertThat(jdbcTemplate.queryForList("SELECT name FROM categories", String.class))
                .contains("ELECTRICAL", "PLUMBING", "NETWORK", "FURNITURE");
    }

    @Test
    void aStaffMemberCannotHaveTheSameSpecialtyTwice() throws Exception {
        TestUser staff = createStaff("rafi");
        long network = seededCategoryId("NETWORK");
        jdbcTemplate.update("INSERT INTO staff_specialties (staff_id, category_id) VALUES (?, ?)", staff.id(), network);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO staff_specialties (staff_id, category_id) VALUES (?, ?)", staff.id(), network))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aSpecialtyCannotPointToAMissingStaffMemberOrCategory() throws Exception {
        TestUser staff = createStaff("rafi");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO staff_specialties (staff_id, category_id) VALUES (?, ?)", staff.id(), 999999L))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO staff_specialties (staff_id, category_id) VALUES (?, ?)", 999999L, seededCategoryId("NETWORK")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theDatabaseRefusesAnInvalidStatus() throws Exception {
        TestUser requester = registerUser("sam");
        long requestId = createRequest(requester.token(), seededCategoryId("NETWORK"), unique("Block")).get("id").asLong();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO status_history (request_id, new_status, changed_by) VALUES (?, 'DONE', ?)",
                requestId, requester.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
