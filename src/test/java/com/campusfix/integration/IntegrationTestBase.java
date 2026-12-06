package com.campusfix.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Starts the whole application against a real PostgreSQL database in a Docker container.
 * Flyway runs every migration, Hibernate validates the entities against the real schema, and requests go through
 * the real security filter chain, so these tests check what the mock-based tests cannot.
 *
 * One container is shared by all integration test classes (and so is the Spring context), so the tests share data.
 * Each test therefore creates its own uniquely named users and locations instead of cleaning up afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf(value = "com.campusfix.integration.IntegrationTestBase#dockerAvailable",
        disabledReason = "Docker is not available, so the PostgreSQL container cannot start")
public abstract class IntegrationTestBase {

    protected static final String ADMIN_EMAIL = "admin@integration.test";
    protected static final String ADMIN_PASSWORD = "AdminPass123";
    protected static final String PASSWORD = "Password123";

    private static PostgreSQLContainer<?> postgres;
    private static String adminToken;

    /** An account created for a test, with a ready-to-use login token. */
    protected record TestUser(long id, String email, String token) {
    }

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected ObjectMapper objectMapper;
    @Autowired
    protected JdbcTemplate jdbcTemplate;

    static boolean dockerAvailable() {
        return DockerClientFactory.instance().isDockerAvailable();
    }

    private static synchronized PostgreSQLContainer<?> startPostgres() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer<>("postgres:16-alpine");
            postgres.start();
        }
        return postgres;
    }

    @DynamicPropertySource
    static void applicationProperties(DynamicPropertyRegistry registry) {
        PostgreSQLContainer<?> database = startPostgres();
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
        registry.add("app.jwt.secret", () -> "integration-test-secret-key-with-more-than-32-characters");
        // The first admin account is created on startup, exactly as in production
        registry.add("app.admin.email", () -> ADMIN_EMAIL);
        registry.add("app.admin.password", () -> ADMIN_PASSWORD);
    }

    // ---------- HTTP helpers ----------

    /** Sends a request, checks the status code and returns the JSON body (an empty node when there is none). */
    protected JsonNode perform(HttpMethod method, String url, String token, Object body, int expectedStatus)
            throws Exception {
        MockHttpServletRequestBuilder builder = request(method, url);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        MvcResult result = mockMvc.perform(builder).andReturn();
        String content = result.getResponse().getContentAsString();
        assertThat(result.getResponse().getStatus())
                .as("%s %s answered with: %s", method, url, content)
                .isEqualTo(expectedStatus);
        return content.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(content);
    }

    protected JsonNode get(String url, String token, int expectedStatus) throws Exception {
        return perform(HttpMethod.GET, url, token, null, expectedStatus);
    }

    protected JsonNode post(String url, String token, Object body, int expectedStatus) throws Exception {
        return perform(HttpMethod.POST, url, token, body, expectedStatus);
    }

    protected JsonNode put(String url, String token, Object body, int expectedStatus) throws Exception {
        return perform(HttpMethod.PUT, url, token, body, expectedStatus);
    }

    protected JsonNode delete(String url, String token, int expectedStatus) throws Exception {
        return perform(HttpMethod.DELETE, url, token, null, expectedStatus);
    }

    // ---------- accounts ----------

    protected static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected String login(String email, String password) throws Exception {
        return post("/api/auth/login", null, Map.of("email", email, "password", password), 200)
                .get("token").asText();
    }

    protected synchronized String adminToken() throws Exception {
        if (adminToken == null) {
            adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        }
        return adminToken;
    }

    /** Registers a normal user through the public endpoint and logs in. */
    protected TestUser registerUser(String prefix) throws Exception {
        String email = unique(prefix) + "@integration.test";
        JsonNode user = post("/api/auth/register", null,
                Map.of("name", prefix + " Tester", "email", email, "password", PASSWORD), 201);
        return new TestUser(user.get("id").asLong(), email, login(email, PASSWORD));
    }

    /** Creates a maintenance staff member as the admin and logs in as them. */
    protected TestUser createStaff(String prefix) throws Exception {
        String email = unique(prefix) + "@integration.test";
        JsonNode staff = post("/api/staff", adminToken(),
                Map.of("name", prefix + " Staff", "email", email, "password", PASSWORD), 201);
        return new TestUser(staff.get("id").asLong(), email, login(email, PASSWORD));
    }

    // ---------- data ----------

    /** The id of one of the seeded categories (ELECTRICAL, PLUMBING, NETWORK, FURNITURE). */
    protected long seededCategoryId(String name) throws Exception {
        for (JsonNode category : get("/api/categories", adminToken(), 200)) {
            if (name.equals(category.get("name").asText())) {
                return category.get("id").asLong();
            }
        }
        throw new AssertionError("Seeded category not found: " + name);
    }

    protected Map<String, Object> requestBody(long categoryId, String building) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("categoryId", categoryId);
        body.put("title", "Problem in " + building);
        body.put("description", "Something is broken here and needs a repair");
        body.put("building", building);
        body.put("floor", "2");
        body.put("room", "Room 5");
        body.put("severity", "MEDIUM");
        body.put("affectedPeople", 5);
        return body;
    }

    /** Creates a request as the given user and returns the response. */
    protected JsonNode createRequest(String token, long categoryId, String building) throws Exception {
        return post("/api/requests", token, requestBody(categoryId, building), 201);
    }

    /** Takes a new request through the whole lifecycle until it is CLOSED and returns its id. */
    protected long createClosedRequest(TestUser requester, TestUser staff, String categoryName) throws Exception {
        long id = createRequest(requester.token(), seededCategoryId(categoryName), unique("Block")).get("id").asLong();
        put("/api/requests/" + id + "/assign", adminToken(), Map.of("staffId", staff.id()), 200);
        post("/api/requests/" + id + "/start", staff.token(), null, 200);
        post("/api/requests/" + id + "/resolve", staff.token(), Map.of("notes", "Fixed"), 200);
        post("/api/requests/" + id + "/confirm", requester.token(), null, 200);
        return id;
    }

    protected long countWhere(String table, String column, long value) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Long.class, value);
        return count == null ? 0 : count;
    }
}
