package com.ridefinder;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class AuthIntegrationTest extends IntegrationTest {

    private String outboxToken(String email, String marker) {
        String body = jdbc.queryForObject("select body_text from email_outbox where to_email = ? order by created_at desc limit 1",
                String.class, email);
        return body.substring(body.indexOf(marker) + marker.length()).split("\\s")[0];
    }

    @Test
    void registrationRequiresSrmDomain() throws Exception {
        JsonNode err = postJson("/api/v1/auth/register", null, Map.of("fullName", "Out Sider", "email", "someone@gmail.com",
                "password", PASSWORD, "department", "X", "yearOfStudy", 1), 400);
        assertThat(err.path("code").asText()).isEqualTo("EMAIL_DOMAIN_NOT_ALLOWED");
    }

    @Test
    void registrationValidatesFields() throws Exception {
        JsonNode err = postJson("/api/v1/auth/register", null, Map.of("fullName", "A", "email", "not-an-email",
                "password", "short", "department", "", "yearOfStudy", 9), 400);
        assertThat(err.path("fieldErrors").has("password")).isTrue();
        assertThat(err.path("fieldErrors").has("email")).isTrue();
        assertThat(err.path("fieldErrors").has("yearOfStudy")).isTrue();
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        Map<String, Object> body = Map.of("fullName", "Dup User", "email", "dup@srmist.edu.in", "password", PASSWORD,
                "department", "CSE", "yearOfStudy", 2);
        postJson("/api/v1/auth/register", null, body, 201);
        postJson("/api/v1/auth/register", null, Map.of("fullName", "Dup User", "email", "DUP@srmist.edu.in", "password", PASSWORD,
                "department", "CSE", "yearOfStudy", 2), 409);
    }

    @Test
    void verifyLoginAndPasswordNeverStoredInPlaintext() throws Exception {
        postJson("/api/v1/auth/register", null, Map.of("fullName", "Neha Verma", "email", "neha@srmist.edu.in",
                "password", PASSWORD, "department", "ECE", "yearOfStudy", 3), 201);
        String hash = jdbc.queryForObject("select password_hash from users where email = 'neha@srmist.edu.in'", String.class);
        assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);

        // Unverified: can log in but cannot use rides
        JsonNode login = postJson("/api/v1/auth/login", null, Map.of("email", "neha@srmist.edu.in", "password", PASSWORD), 200);
        getJson("/api/v1/rides", login.path("accessToken").asText(), 403);

        String token = outboxToken("neha@srmist.edu.in", "token=");
        JsonNode verified = postJson("/api/v1/auth/verify-email", null, Map.of("token", token), 200);
        assertThat(verified.path("user").path("emailVerified").asBoolean()).isTrue();
        postJson("/api/v1/auth/verify-email", null, Map.of("token", token), 400); // single use

        login = postJson("/api/v1/auth/login", null, Map.of("email", "neha@srmist.edu.in", "password", PASSWORD), 200);
        getJson("/api/v1/rides", login.path("accessToken").asText(), 200);
        postJson("/api/v1/auth/login", null, Map.of("email", "neha@srmist.edu.in", "password", "Wrong@1234"), 401);
    }

    @Test
    void refreshTokenRotationAndReuseDetection() throws Exception {
        student("rota", "MALE");
        MvcResult res = mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                .content(json.writeValueAsString(Map.of("email", "rota@srmist.edu.in", "password", PASSWORD)))).andReturn();
        Cookie first = res.getResponse().getCookie("rf_refresh");
        assertThat(first).isNotNull();
        assertThat(first.isHttpOnly()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from refresh_tokens where token_hash = ?", Integer.class, first.getValue())).isZero();

        MvcResult rotated = mvc.perform(post("/api/v1/auth/refresh").cookie(first).header("X-Requested-With", "test")).andReturn();
        assertThat(rotated.getResponse().getStatus()).isEqualTo(200);
        Cookie second = rotated.getResponse().getCookie("rf_refresh");
        assertThat(second.getValue()).isNotEqualTo(first.getValue());

        // Reusing the old token revokes the whole family, including the new one.
        assertThat(mvc.perform(post("/api/v1/auth/refresh").cookie(first).header("X-Requested-With", "test")).andReturn()
                .getResponse().getStatus()).isEqualTo(401);
        assertThat(mvc.perform(post("/api/v1/auth/refresh").cookie(second).header("X-Requested-With", "test")).andReturn()
                .getResponse().getStatus()).isEqualTo(401);
        // CSRF guard
        assertThat(mvc.perform(post("/api/v1/auth/refresh").cookie(second)).andReturn().getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    void passwordResetInvalidatesExistingSessions() throws Exception {
        TestUser u = student("resetme", "FEMALE");
        postJson("/api/v1/auth/forgot-password", null, Map.of("email", u.email()), 202);
        postJson("/api/v1/auth/forgot-password", null, Map.of("email", "nobody@srmist.edu.in"), 202); // no enumeration
        String token = outboxToken(u.email(), "token=");
        postJson("/api/v1/auth/reset-password", null, Map.of("token", token, "password", "NewPass@456"), 200);
        getJson("/api/v1/users/me", u.token(), 401); // old access token is dead (token version bumped)
        postJson("/api/v1/auth/login", null, Map.of("email", u.email(), "password", "NewPass@456"), 200);
    }

    @Test
    void suspendedUserIsLockedOut() throws Exception {
        TestUser admin = admin("boss");
        TestUser u = student("naughty", "MALE");
        postJson("/api/v1/admin/users/" + u.id() + "/suspend", admin.token(), Map.of("days", 7, "reason", "test"), 200);
        getJson("/api/v1/users/me", u.token(), 401);
        JsonNode err = postJson("/api/v1/auth/login", null, Map.of("email", u.email(), "password", PASSWORD), 403);
        assertThat(err.path("code").asText()).isEqualTo("ACCOUNT_SUSPENDED");
        assertThat(jdbc.queryForObject("select count(*) from admin_audit_logs where action = 'USER_SUSPENDED'", Integer.class)).isEqualTo(1);
    }
}
