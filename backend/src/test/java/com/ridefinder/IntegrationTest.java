package com.ridefinder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Base class for integration tests against a real PostgreSQL + PostGIS database.
 * <ul>
 *   <li>When Docker is available, a {@code postgis/postgis} Testcontainer is started automatically.</li>
 *   <li>Otherwise the tests use {@code TEST_DATABASE_URL} (default: local PostGIS on port 5433, database
 *       {@code ridefinder_test}) - see DEVELOPMENT.md.</li>
 * </ul>
 * Tables are truncated before each test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {
    static final PostgreSQLContainer<?> POSTGIS;

    static {
        PostgreSQLContainer<?> c = null;
        boolean docker = false;
        try {
            // An explicit TEST_DATABASE_URL (e.g. a CI service container) takes precedence over Testcontainers.
            docker = System.getenv("TEST_DATABASE_URL") == null && DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable t) {
            docker = false;
        }
        if (docker) {
            c = new PostgreSQLContainer<>(DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"));
            c.start();
        }
        POSTGIS = c;
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        if (POSTGIS != null) {
            registry.add("spring.datasource.url", POSTGIS::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGIS::getUsername);
            registry.add("spring.datasource.password", POSTGIS::getPassword);
        }
    }

    public static final String PASSWORD = "Testing@123";
    public static final Map<String, Object> POTHERI = place("Potheri Railway Station", 12.8216, 80.0377);
    public static final Map<String, Object> AIRPORT = place("Chennai International Airport", 12.9941, 80.1709);
    public static final Map<String, Object> ESTANCIA = place("Estancia, Potheri", 12.8352, 80.0505);
    public static final Map<String, Object> GUINDY = place("Guindy", 13.0067, 80.2206);
    public static final Map<String, Object> TAMBARAM = place("Tambaram", 12.9249, 80.1000);

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("""
                truncate table admin_audit_logs, trip_shares, blocked_users, reports, reviews, saved_routes,
                  notifications, messages, ride_participants, ride_requests, rides, email_outbox,
                  verification_tokens, refresh_tokens, emergency_contacts, user_preferences, users cascade
                """);
    }

    public static Map<String, Object> place(String name, double lat, double lng) {
        return Map.of("name", name, "location", Map.of("lat", lat, "lng", lng));
    }

    public record TestUser(UUID id, String email, String token) {}

    /** Registers, verifies (via the stored token) and logs in a student. */
    protected TestUser student(String handle, String gender) throws Exception {
        String email = handle + "@srmist.edu.in";
        perform(post("/api/v1/auth/register"), null, Map.of("fullName", capitalize(handle) + " Test", "email", email,
                "password", PASSWORD, "department", "CSE", "yearOfStudy", 2), 201);
        jdbc.update("update users set email_verified = true, verification_level = 'EMAIL_VERIFIED', gender = ? where email = ?",
                gender, email);
        JsonNode login = perform(post("/api/v1/auth/login"), null, Map.of("email", email, "password", PASSWORD), 200);
        return new TestUser(UUID.fromString(login.path("user").path("id").asText()), email, login.path("accessToken").asText());
    }

    protected TestUser admin(String handle) throws Exception {
        TestUser u = student(handle, "UNDISCLOSED");
        jdbc.update("update users set role = 'ADMIN' where id = ?", u.id());
        return u;
    }

    protected String rideJson(Map<String, Object> from, Map<String, Object> to, Instant departure, int seats, boolean womenOnly)
            throws Exception {
        return json.writeValueAsString(Map.of("origin", from, "destination", to, "departureTime", departure.toString(),
                "flexibilityMinutes", 20, "totalSeats", seats, "vehicleType", "CAB", "estimatedFare", 1200,
                "womenOnly", womenOnly));
    }

    protected UUID createRide(TestUser host, Map<String, Object> from, Map<String, Object> to, int seats) throws Exception {
        return createRide(host, from, to, seats, inDays(2));
    }

    protected UUID createRide(TestUser host, Map<String, Object> from, Map<String, Object> to, int seats, Instant departure)
            throws Exception {
        JsonNode r = perform(post("/api/v1/rides"), host.token(), rideJson(from, to, departure, seats, false), 201);
        return UUID.fromString(r.path("ride").path("id").asText());
    }

    protected UUID request(TestUser rider, UUID rideId, Map<String, Object> pickup, Map<String, Object> drop) throws Exception {
        JsonNode r = perform(post("/api/v1/rides/" + rideId + "/requests"), rider.token(),
                Map.of("pickup", pickup, "dropoff", drop), 201);
        return UUID.fromString(r.path("id").asText());
    }

    protected static Instant inDays(int days) {
        return Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
    }

    protected JsonNode perform(MockHttpServletRequestBuilder req, String token, Object body, int expectedStatus) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body instanceof String s ? s : json.writeValueAsString(body));
        }
        MvcResult res = mvc.perform(req).andReturn();
        String content = res.getResponse().getContentAsString();
        if (res.getResponse().getStatus() != expectedStatus) {
            throw new AssertionError("Expected " + expectedStatus + " but got " + res.getResponse().getStatus() + ": " + content);
        }
        return content.isEmpty() ? json.createObjectNode() : json.readTree(content);
    }

    protected JsonNode getJson(String url, String token, int status) throws Exception {
        return perform(get(url), token, null, status);
    }

    protected JsonNode postJson(String url, String token, Object body, int status) throws Exception {
        return perform(post(url), token, body, status);
    }

    protected JsonNode patchJson(String url, String token, Object body, int status) throws Exception {
        return perform(patch(url), token, body, status);
    }

    private static String capitalize(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
