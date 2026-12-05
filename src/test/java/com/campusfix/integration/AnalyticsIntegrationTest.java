package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** The admin analytics numbers, calculated by real SQL queries on real data. */
class AnalyticsIntegrationTest extends IntegrationTestBase {

    private JsonNode analytics() throws Exception {
        return get("/api/admin/analytics", adminToken(), 200);
    }

    private long sum(JsonNode counts) {
        long total = 0;
        for (JsonNode count : counts) {
            total += count.asLong();
        }
        return total;
    }

    @Test
    void onlyAnAdminMaySeeTheAnalytics() throws Exception {
        TestUser user = registerUser("sam");
        TestUser staff = createStaff("rafi");

        get("/api/admin/analytics", null, 401);
        get("/api/admin/analytics", user.token(), 403);
        get("/api/admin/analytics", staff.token(), 403);
    }

    @Test
    void theOverviewHasTheExpectedShapeAndAddsUp() throws Exception {
        JsonNode result = analytics();

        assertThat(sum(result.get("byStatus"))).isEqualTo(result.get("totalRequests").asLong());
        assertThat(result.get("openRequests").asLong() + result.get("closedRequests").asLong())
                .isEqualTo(result.get("totalRequests").asLong());
        assertThat(sum(result.get("bySeverity"))).isEqualTo(result.get("totalRequests").asLong());
        long perCategory = 0;
        for (JsonNode item : result.get("byCategory")) {
            perCategory += item.get("count").asLong();
        }
        assertThat(perCategory).isEqualTo(result.get("totalRequests").asLong());
        assertThat(sum(result.get("ratingDistribution"))).isEqualTo(result.get("feedbackCount").asLong());
        assertThat(result.get("ratingDistribution").fieldNames()).toIterable().containsExactly("1", "2", "3", "4", "5");

        // The last 14 days, ending today (UTC), in order
        JsonNode days = result.get("requestsPerDay");
        assertThat(days).hasSize(14);
        assertThat(days.get(13).get("date").asText()).isEqualTo(LocalDate.now(ZoneOffset.UTC).toString());
    }

    @Test
    void theNumbersMoveWhenWorkIsDoneAndRatingsAreGiven() throws Exception {
        JsonNode before = analytics();
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");

        // Two closed requests rated 5 and 3, one still being worked on, one not assigned yet
        long first = createClosedRequest(requester, staff, "NETWORK");
        long second = createClosedRequest(requester, staff, "NETWORK");
        post("/api/requests/" + first + "/feedback", requester.token(), Map.of("rating", 5), 201);
        post("/api/requests/" + second + "/feedback", requester.token(), Map.of("rating", 3, "comment", "Slow"), 201);
        long working = createRequest(requester.token(), seededCategoryId("PLUMBING"), unique("Block")).get("id").asLong();
        put("/api/requests/" + working + "/assign", adminToken(), Map.of("staffId", staff.id()), 200);
        post("/api/requests/" + working + "/start", staff.token(), null, 200);
        createRequest(requester.token(), seededCategoryId("ELECTRICAL"), unique("Block"));

        JsonNode after = analytics();

        assertThat(after.get("totalRequests").asLong() - before.get("totalRequests").asLong()).isEqualTo(4);
        assertThat(after.get("closedRequests").asLong() - before.get("closedRequests").asLong()).isEqualTo(2);
        assertThat(after.get("openRequests").asLong() - before.get("openRequests").asLong()).isEqualTo(2);
        assertThat(after.get("byStatus").get("SUBMITTED").asLong() - before.get("byStatus").get("SUBMITTED").asLong()).isEqualTo(1);
        assertThat(after.get("byStatus").get("IN_PROGRESS").asLong() - before.get("byStatus").get("IN_PROGRESS").asLong()).isEqualTo(1);
        assertThat(after.get("feedbackCount").asLong() - before.get("feedbackCount").asLong()).isEqualTo(2);
        assertThat(after.get("ratingDistribution").get("5").asLong() - before.get("ratingDistribution").get("5").asLong()).isEqualTo(1);
        assertThat(after.get("ratingDistribution").get("3").asLong() - before.get("ratingDistribution").get("3").asLong()).isEqualTo(1);
        assertThat(after.get("averageRating").asDouble()).isBetween(1.0, 5.0);
        assertThat(after.get("averageResolutionHours").isNull()).isFalse();
        assertThat(after.get("averageResolutionHours").asDouble()).isGreaterThanOrEqualTo(0.0);
        assertThat(after.get("requestsPerDay").get(13).get("count").asLong()).isGreaterThanOrEqualTo(4);

        // This staff member is new, so their row is exact
        JsonNode row = null;
        for (JsonNode candidate : after.get("staff")) {
            if (candidate.get("staffId").asLong() == staff.id()) {
                row = candidate;
            }
        }
        assertThat(row).as("staff row").isNotNull();
        assertThat(row.get("assigned").asLong()).isEqualTo(3);
        assertThat(row.get("active").asLong()).isEqualTo(1);
        assertThat(row.get("completed").asLong()).isEqualTo(2);
        assertThat(row.get("ratings").asLong()).isEqualTo(2);
        assertThat(row.get("averageRating").asDouble()).isEqualTo(4.0);
    }
}
