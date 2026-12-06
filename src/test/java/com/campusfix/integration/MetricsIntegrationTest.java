package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.context.TestPropertySource;

/**
 * Checks the Prometheus endpoint of the running application, with the endpoint exposed the way
 * docker-compose.yml does it. Everything Prometheus and the Grafana dashboard rely on must be in the output.
 */
// Spring Boot switches metrics export off in @SpringBootTest, so no Prometheus registry (and no endpoint) would exist.
// This annotation turns it back on, as it is in the running application.
@AutoConfigureObservability
@TestPropertySource(properties = "management.endpoints.web.exposure.include=health,info,prometheus")
class MetricsIntegrationTest extends IntegrationTestBase {

    private String scrape() throws Exception {
        var response = mockMvc.perform(MockMvcRequestBuilders.get("/actuator/prometheus")).andReturn().getResponse();
        assertThat(response.getStatus()).as("GET /actuator/prometheus").isEqualTo(200);
        return response.getContentAsString();
    }

    @Test
    void prometheusCanScrapeTheApplicationWithoutALogin() throws Exception {
        String metrics = scrape();

        assertThat(metrics).contains("# HELP jvm_memory_used_bytes");
        assertThat(metrics).contains("application=\"campusfix-backend\"");
        assertThat(metrics).contains("hikaricp_connections_max");
        assertThat(metrics).contains("process_cpu_usage");
    }

    @Test
    void theBusinessMetricsFollowWhatHappensInTheApplication() throws Exception {
        TestUser requester = registerUser("sam");
        TestUser staff = createStaff("rafi");
        long id = createRequest(requester.token(), seededCategoryId("NETWORK"), unique("Block")).get("id").asLong();
        put("/api/requests/" + id + "/assign", adminToken(), Map.of("staffId", staff.id()), 200);
        post("/api/requests/" + id + "/start", staff.token(), null, 200);
        post("/api/requests/" + id + "/resolve", staff.token(), Map.of("notes", "Fixed"), 200);

        String metrics = scrape();

        assertThat(metrics).contains("campusfix_requests_submitted_total{application=\"campusfix-backend\",category=\"NETWORK\"}");
        assertThat(metrics).contains("campusfix_requests_transitions_total");
        assertThat(metrics).contains("from=\"ASSIGNED\"");
        assertThat(metrics).contains("campusfix_requests_resolution_time_seconds_count");
        // One gauge per status, read from the database
        for (String status : new String[] {"SUBMITTED", "ASSIGNED", "IN_PROGRESS", "RESOLVED", "CLOSED"}) {
            assertThat(metrics).contains("campusfix_requests_by_status{application=\"campusfix-backend\",status=\"" + status + "\"}");
        }
    }

    @Test
    void httpLatencyIsRecordedWithBucketsForThePercentilePanels() throws Exception {
        get("/api/requests", adminToken(), 200);

        String metrics = scrape();

        assertThat(metrics).contains("http_server_requests_seconds_bucket");
        assertThat(metrics).contains("outcome=\"SUCCESS\"");
    }
}
