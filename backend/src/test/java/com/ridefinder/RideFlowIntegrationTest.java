package com.ridefinder;

import com.fasterxml.jackson.databind.JsonNode;
import com.ridefinder.common.ApiException;
import com.ridefinder.requests.RequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class RideFlowIntegrationTest extends IntegrationTest {
    @Autowired RequestService requestService;

    private JsonNode search(TestUser u, Map<String, Object> from, Map<String, Object> to, Instant when) throws Exception {
        return postJson("/api/v1/matches/search", u.token(), Map.of("origin", from, "destination", to,
                "departureTime", when.toString(), "flexibilityMinutes", 30), 200);
    }

    @Test
    void overlappingJourneyIsMatchedAndOppositeIsNot() throws Exception {
        TestUser host = student("hosta", "MALE");
        TestUser rider = student("ridera", "FEMALE");
        Instant dep = inDays(2);
        JsonNode created = postJson("/api/v1/rides", host.token(), rideJson(POTHERI, AIRPORT, dep, 3, false), 201);
        String rideId = created.path("ride").path("id").asText();
        assertThat(created.path("ride").path("routeSource").asText()).isEqualTo("ESTIMATE");

        JsonNode res = search(rider, ESTANCIA, GUINDY, dep.plus(15, ChronoUnit.MINUTES));
        assertThat(res.path("matches")).hasSize(1);
        JsonNode m = res.path("matches").get(0);
        assertThat(m.path("ride").path("id").asText()).isEqualTo(rideId);
        assertThat(m.path("score").asInt()).isPositive();
        assertThat(m.path("reasons").size()).isGreaterThan(2);
        assertThat(m.path("estimatedContribution").asInt()).isBetween(1, 1200);

        assertThat(search(rider, AIRPORT, POTHERI, dep).path("matches")).isEmpty();               // opposite direction
        assertThat(search(rider, ESTANCIA, GUINDY, dep.plus(4, ChronoUnit.HOURS)).path("matches")).isEmpty(); // time
        assertThat(search(host, ESTANCIA, GUINDY, dep).path("matches")).isEmpty();                // own ride
    }

    @Test
    void cancelledAndFullRidesAreNotMatched() throws Exception {
        TestUser host = student("hostb", "MALE");
        TestUser rider = student("riderb", "MALE");
        TestUser other = student("otherb", "MALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 1);
        Instant dep = Instant.parse(getJson("/api/v1/rides/" + ride, host.token(), 200).path("ride").path("departureTime").asText());
        UUID req = request(other, ride, POTHERI, AIRPORT);
        postJson("/api/v1/requests/" + req + "/accept", host.token(), null, 200);
        assertThat(search(rider, ESTANCIA, GUINDY, dep).path("matches")).isEmpty(); // full

        // A host can't publish two rides within an hour of each other.
        postJson("/api/v1/rides", host.token(), rideJson(ESTANCIA, TAMBARAM, dep, 2, false), 409);
        TestUser host2 = student("hostb2", "MALE");
        UUID ride2 = createRide(host2, ESTANCIA, TAMBARAM, 2);
        assertThat(search(rider, ESTANCIA, TAMBARAM, dep).path("matches")).hasSize(1);
        postJson("/api/v1/rides/" + ride2 + "/cancel", host2.token(), Map.of("reason", "plans changed"), 200);
        assertThat(search(rider, ESTANCIA, TAMBARAM, dep).path("matches")).isEmpty(); // cancelled
    }

    @Test
    void joinWorkflowAndLifecycle() throws Exception {
        TestUser host = student("hostc", "MALE");
        TestUser rider = student("riderc", "FEMALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 2);

        UUID req = request(rider, ride, ESTANCIA, GUINDY);
        postJson("/api/v1/rides/" + ride + "/requests", rider.token(), Map.of("pickup", ESTANCIA, "dropoff", GUINDY), 409);
        JsonNode list = getJson("/api/v1/rides/" + ride + "/requests", host.token(), 200);
        assertThat(list).hasSize(1);
        getJson("/api/v1/rides/" + ride + "/requests", rider.token(), 403);

        // Opposite-direction request is refused server-side regardless of client claims.
        TestUser sneaky = student("sneaky", "MALE");
        JsonNode bad = postJson("/api/v1/rides/" + ride + "/requests", sneaky.token(), Map.of("pickup", AIRPORT, "dropoff", POTHERI), 400);
        assertThat(bad.path("code").asText()).isEqualTo("ROUTE_MISMATCH");

        postJson("/api/v1/requests/" + req + "/accept", rider.token(), null, 403);
        postJson("/api/v1/requests/" + req + "/accept", host.token(), null, 200);
        postJson("/api/v1/requests/" + req + "/accept", host.token(), null, 409);
        JsonNode detail = getJson("/api/v1/rides/" + ride, rider.token(), 200);
        assertThat(detail.path("viewerRole").asText()).isEqualTo("PARTICIPANT");
        assertThat(detail.path("ride").path("seatsAvailable").asInt()).isEqualTo(1);
        int sum = 0;
        for (JsonNode line : detail.path("fare").path("lines")) sum += line.path("amount").asInt();
        assertThat(sum).isEqualTo(1200);

        // Rider leaves -> seat returns
        postJson("/api/v1/rides/" + ride + "/leave", rider.token(), null, 204);
        assertThat(getJson("/api/v1/rides/" + ride, host.token(), 200).path("ride").path("seatsAvailable").asInt()).isEqualTo(2);

        // Lifecycle guards
        postJson("/api/v1/rides/" + ride + "/complete", host.token(), null, 409); // not started
        postJson("/api/v1/rides/" + ride + "/start", host.token(), null, 409);    // too early (2 days ahead)
        postJson("/api/v1/rides/" + ride + "/cancel", rider.token(), Map.of(), 403);
        postJson("/api/v1/rides/" + ride + "/cancel", host.token(), Map.of(), 200);
        postJson("/api/v1/rides/" + ride + "/cancel", host.token(), Map.of(), 409);
    }

    @Test
    void capacityCannotBeExceededUnderConcurrentAccepts() throws Exception {
        TestUser host = student("hostd", "MALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 1);
        List<UUID> requests = new ArrayList<>();
        for (int i = 0; i < 6; i++) requests.add(request(student("racer" + i, "MALE"), ride, ESTANCIA, AIRPORT));

        ExecutorService pool = Executors.newFixedThreadPool(requests.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (UUID r : requests) {
            Callable<Boolean> task = () -> {
                start.await();
                try {
                    requestService.accept(r, host.id());
                    return true;
                } catch (ApiException e) {
                    return false;
                }
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        int accepted = 0;
        for (Future<Boolean> f : results) if (f.get()) accepted++;
        pool.shutdown();

        assertThat(accepted).isEqualTo(1);
        assertThat(jdbc.queryForObject("select seats_available from rides where id = ?", Integer.class, ride)).isZero();
        assertThat(jdbc.queryForObject("select status from rides where id = ?", String.class, ride)).isEqualTo("FULL");
        assertThat(jdbc.queryForObject("select count(*) from ride_participants where ride_id = ? and status = 'CONFIRMED'",
                Integer.class, ride)).isEqualTo(1);
    }

    @Test
    void womenOnlyRidesAreEnforcedOnTheServer() throws Exception {
        TestUser man = student("mhost", "MALE");
        postJson("/api/v1/rides", man.token(), rideJson(POTHERI, AIRPORT, inDays(2), 2, true), 400);

        TestUser woman = student("whost", "FEMALE");
        JsonNode r = postJson("/api/v1/rides", woman.token(), rideJson(POTHERI, AIRPORT, inDays(2), 2, true), 201);
        String id = r.path("ride").path("id").asText();
        TestUser rider = student("mrider", "MALE");
        getJson("/api/v1/rides/" + id, rider.token(), 404);
        postJson("/api/v1/rides/" + id + "/requests", rider.token(), Map.of("pickup", POTHERI, "dropoff", AIRPORT), 404);
        assertThat(getJson("/api/v1/rides", rider.token(), 200).path("totalItems").asInt()).isZero();

        TestUser wrider = student("wrider", "FEMALE");
        assertThat(getJson("/api/v1/rides", wrider.token(), 200).path("totalItems").asInt()).isEqualTo(1);
        postJson("/api/v1/rides/" + id + "/requests", wrider.token(), Map.of("pickup", POTHERI, "dropoff", AIRPORT), 201);
        // Gender is never exposed to other users
        assertThat(getJson("/api/v1/users/" + woman.id(), rider.token(), 200).has("gender")).isFalse();
    }

    @Test
    void reviewsOnlyAfterCompletionAndOnlyBetweenTravellers() throws Exception {
        TestUser host = student("hoste", "MALE");
        TestUser rider = student("ridere", "FEMALE");
        TestUser stranger = student("strangere", "MALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 2);
        postJson("/api/v1/requests/" + request(rider, ride, POTHERI, AIRPORT) + "/accept", host.token(), null, 200);
        postJson("/api/v1/rides/" + ride + "/reviews", rider.token(), Map.of("revieweeId", host.id(), "rating", 5), 409);

        jdbc.update("update rides set departure_time = now() + interval '10 minutes' where id = ?", ride);
        postJson("/api/v1/rides/" + ride + "/start", host.token(), null, 200);
        postJson("/api/v1/rides/" + ride + "/complete", host.token(), null, 200);

        postJson("/api/v1/rides/" + ride + "/reviews", rider.token(), Map.of("revieweeId", host.id(), "rating", 4, "comment", "Nice"), 201);
        postJson("/api/v1/rides/" + ride + "/reviews", rider.token(), Map.of("revieweeId", host.id(), "rating", 5), 409);
        postJson("/api/v1/rides/" + ride + "/reviews", stranger.token(), Map.of("revieweeId", host.id(), "rating", 1), 403);
        postJson("/api/v1/rides/" + ride + "/reviews", rider.token(), Map.of("revieweeId", rider.id(), "rating", 5), 400);
        postJson("/api/v1/rides/" + ride + "/reviews", host.token(), Map.of("revieweeId", rider.id(), "rating", 5), 201);

        JsonNode profile = getJson("/api/v1/users/" + host.id(), rider.token(), 200);
        assertThat(profile.path("rating").asDouble()).isEqualTo(4.0);
        assertThat(profile.path("ridesCompleted").asInt()).isEqualTo(1);
    }
}
