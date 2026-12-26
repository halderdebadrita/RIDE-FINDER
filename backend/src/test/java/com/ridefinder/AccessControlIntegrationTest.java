package com.ridefinder;

import com.fasterxml.jackson.databind.JsonNode;
import com.ridefinder.chat.ChatService;
import com.ridefinder.savedroutes.SavedRouteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AccessControlIntegrationTest extends IntegrationTest {
    @Autowired ChatService chat;
    @Autowired SavedRouteService savedRoutes;

    @Test
    void privateRideDataIsProtected() throws Exception {
        TestUser host = student("hostx", "MALE");
        TestUser rider = student("riderx", "MALE");
        TestUser outsider = student("outsiderx", "MALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 2);
        postJson("/api/v1/requests/" + request(rider, ride, POTHERI, AIRPORT) + "/accept", host.token(), null, 200);

        postJson("/api/v1/rides/" + ride + "/messages", rider.token(), Map.of("body", "Hello!"), 201);
        getJson("/api/v1/rides/" + ride + "/messages", outsider.token(), 403);
        postJson("/api/v1/rides/" + ride + "/messages", outsider.token(), Map.of("body", "let me in"), 403);
        assertThat(chat.canAccess(ride, outsider.id())).isFalse();
        assertThat(chat.canAccess(ride, rider.id())).isTrue();

        JsonNode outsiderView = getJson("/api/v1/rides/" + ride, outsider.token(), 200);
        assertThat(outsiderView.has("participants")).isFalse();
        assertThat(outsiderView.has("fare")).isFalse();
        patchJson("/api/v1/rides/" + ride, outsider.token(), Map.of("estimatedFare", 1), 403);
        getJson("/api/v1/rides/" + ride, null, 401);
    }

    @Test
    void adminEndpointsRequireAdminRole() throws Exception {
        TestUser student = student("plain", "MALE");
        getJson("/api/v1/admin/dashboard", student.token(), 403);
        getJson("/api/v1/admin/users", student.token(), 403);
        postJson("/api/v1/admin/users/" + student.id() + "/suspend", student.token(), Map.of("days", 1), 403);

        TestUser admin = admin("chief");
        JsonNode dash = getJson("/api/v1/admin/dashboard", admin.token(), 200);
        assertThat(dash.path("registeredStudents").asInt()).isEqualTo(2);
        assertThat(getJson("/api/v1/admin/users?q=plain", admin.token(), 200).path("totalItems").asInt()).isEqualTo(1);
        postJson("/api/v1/admin/users/" + admin.id() + "/suspend", admin.token(), Map.of("days", 1), 400); // not self
    }

    @Test
    void reportsFlowToAdminReviewQueue() throws Exception {
        TestUser reporter = student("reporter", "FEMALE");
        TestUser bad = student("badactor", "MALE");
        TestUser admin = admin("mod");
        JsonNode r = postJson("/api/v1/reports", reporter.token(), Map.of("reportedUserId", bad.id(), "category", "HARASSMENT",
                "description", "Sent repeated unwanted messages."), 201);
        postJson("/api/v1/reports", reporter.token(), Map.of("reportedUserId", reporter.id(), "category", "OTHER",
                "description", "Reporting myself for fun"), 400);
        JsonNode queue = getJson("/api/v1/admin/reports?status=OPEN", admin.token(), 200);
        assertThat(queue.path("totalItems").asInt()).isEqualTo(1);
        patchJson("/api/v1/admin/reports/" + r.path("id").asText(), admin.token(),
                Map.of("status", "RESOLVED", "resolutionNote", "Warned user"), 200);
        assertThat(jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = 'REPORT_FILED'",
                Integer.class, admin.id())).isEqualTo(1);
    }

    @Test
    void savedRouteAlertsAreDeduplicated() throws Exception {
        TestUser rider = student("saver", "FEMALE");
        postJson("/api/v1/saved-routes", rider.token(), Map.of("label", "Airport", "origin", ESTANCIA, "destination", AIRPORT,
                "daysOfWeek", 127, "windowStart", "00:00:00", "windowEnd", "23:59:00", "alertsEnabled", true), 201);
        TestUser host = student("hosty", "MALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 3);
        savedRoutes.alertForRide(ride);
        savedRoutes.alertForRide(ride);
        assertThat(jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = 'RIDE_ALERT'",
                Integer.class, rider.id())).isEqualTo(1);
        JsonNode list = getJson("/api/v1/notifications", rider.token(), 200);
        String id = list.path("items").get(0).path("id").asText();
        assertThat(getJson("/api/v1/notifications/unread-count", rider.token(), 200).path("count").asInt()).isEqualTo(1);
        patchJson("/api/v1/notifications/" + id + "/read", rider.token(), Map.of("read", true), 200);
        assertThat(getJson("/api/v1/notifications/unread-count", rider.token(), 200).path("count").asInt()).isZero();
        patchJson("/api/v1/notifications/" + id + "/read", host.token(), Map.of("read", true), 404);
    }

    @Test
    void tripShareLinksAreRevocableAndOpaque() throws Exception {
        TestUser host = student("sharer", "FEMALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 2);
        JsonNode share = postJson("/api/v1/rides/" + ride + "/shares", host.token(),
                Map.of("hours", 2, "includeParticipants", false, "includeEmergencyContacts", false), 201);
        String token = share.path("token").asText();
        assertThat(jdbc.queryForObject("select count(*) from trip_shares where token_hash = ?", Integer.class, token)).isZero();
        JsonNode pub = getJson("/api/v1/public/trips/" + token, null, 200);
        assertThat(pub.path("hostFirstName").asText()).isEqualTo("Sharer");
        assertThat(pub.toString()).doesNotContain("@srmist.edu.in");
        getJson("/api/v1/public/trips/" + token + "x", null, 404);
        postJson("/api/v1/shares/" + share.path("id").asText() + "/revoke", host.token(), null, 204);
        getJson("/api/v1/public/trips/" + token, null, 404);
    }
}
