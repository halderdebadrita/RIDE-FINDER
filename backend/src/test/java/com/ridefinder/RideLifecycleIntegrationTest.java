package com.ridefinder;

import com.fasterxml.jackson.databind.JsonNode;
import com.ridefinder.rides.RideLifecycleJobs;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.rides.RideService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Stale-ride expiry and departure reminders (the scheduled jobs are disabled in tests and driven directly). */
class RideLifecycleIntegrationTest extends IntegrationTest {
    @Autowired RideService rideService;
    @Autowired RideRepository rideRepo;
    @Autowired Clock clock;
    RideLifecycleJobs jobs;

    @BeforeEach
    void jobs() {
        jobs = new RideLifecycleJobs(rideService, rideRepo, clock, Duration.ofHours(6), Duration.ofHours(12));
    }

    private void setDeparture(UUID ride, Instant when) {
        jdbc.update("update rides set departure_time = ? where id = ?", Timestamp.from(when), ride);
    }

    private String status(UUID ride) {
        return jdbc.queryForObject("select status from rides where id = ?", String.class, ride);
    }

    private int notifications(UUID user, String type) {
        return jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = ?", Integer.class, user, type);
    }

    @Test
    void staleRidesAreClosedWithoutPenalisingTheHost() throws Exception {
        TestUser host = student("lchost", "MALE");
        TestUser rider = student("lcrider", "FEMALE");
        TestUser waiting = student("lcwaiting", "MALE");

        // Nobody aboard, one unanswered request -> cancelled as expired, request rejected.
        UUID empty = createRide(host, POTHERI, AIRPORT, 2);
        UUID pending = request(waiting, empty, POTHERI, AIRPORT);
        // Confirmed rider -> completed automatically, reviews unlocked.
        UUID joined = createRide(host, ESTANCIA, GUINDY, 2, inDays(3));
        postJson("/api/v1/requests/" + request(rider, joined, ESTANCIA, GUINDY) + "/accept", host.token(), null, 200);
        // Departed only 2 hours ago -> left alone (inside the grace period).
        UUID recent = createRide(host, POTHERI, TAMBARAM, 2, inDays(4));
        // Started but never completed, 13 hours ago -> completed.
        UUID started = createRide(host, TAMBARAM, POTHERI, 2, inDays(5));

        Instant now = Instant.now();
        setDeparture(empty, now.minus(Duration.ofHours(7)));
        setDeparture(joined, now.minus(Duration.ofHours(7)));
        setDeparture(recent, now.minus(Duration.ofHours(2)));
        setDeparture(started, now.minus(Duration.ofHours(13)));
        jdbc.update("update rides set status = 'IN_PROGRESS', started_at = now() where id = ?", started);

        assertThat(jobs.expireStaleRides()).isEqualTo(3);

        assertThat(status(empty)).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("select status from ride_requests where id = ?", String.class, pending)).isEqualTo("REJECTED");
        assertThat(notifications(waiting.id(), "REQUEST_EXPIRED")).isEqualTo(1);
        assertThat(notifications(host.id(), "RIDE_EXPIRED")).isEqualTo(1);

        assertThat(status(joined)).isEqualTo("COMPLETED");
        assertThat(status(recent)).isEqualTo("OPEN");
        assertThat(status(started)).isEqualTo("COMPLETED");

        JsonNode me = getJson("/api/v1/users/me", host.token(), 200);
        assertThat(me.get("ridesCancelled").asInt()).isZero();
        assertThat(me.get("ridesCompleted").asInt()).isEqualTo(2);
        postJson("/api/v1/rides/" + joined + "/reviews", rider.token(), Map.of("revieweeId", host.id(), "rating", 5), 201);

        // Idempotent: a second run changes nothing.
        assertThat(jobs.expireStaleRides()).isZero();
        assertThat(notifications(host.id(), "RIDE_EXPIRED")).isEqualTo(1);
    }

    @Test
    void remindersGoToMembersOnceAndNeverBoth() throws Exception {
        TestUser host = student("rmhost", "MALE");
        TestUser rider = student("rmrider", "FEMALE");
        TestUser requester = student("rmrequester", "MALE");
        TestUser loner = student("rmloner", "MALE");

        UUID ride = createRide(host, POTHERI, AIRPORT, 3);
        postJson("/api/v1/requests/" + request(rider, ride, POTHERI, AIRPORT) + "/accept", host.token(), null, 200);
        request(requester, ride, POTHERI, AIRPORT); // pending: not a member, no reminder
        UUID solo = createRide(loner, ESTANCIA, GUINDY, 2); // nobody joined: no reminder

        Instant now = Instant.now();
        setDeparture(ride, now.plus(Duration.ofMinutes(45)));
        setDeparture(solo, now.plus(Duration.ofMinutes(45)));
        assertThat(rideService.sendDepartureReminders()).isEqualTo(2);
        assertThat(rideService.sendDepartureReminders()).isZero(); // deduplicated

        setDeparture(ride, now.plus(Duration.ofMinutes(10)));
        assertThat(rideService.sendDepartureReminders()).isEqualTo(2);

        assertThat(notifications(host.id(), "DEPARTURE_REMINDER")).isEqualTo(2);
        assertThat(notifications(rider.id(), "DEPARTURE_REMINDER")).isEqualTo(2);
        assertThat(notifications(requester.id(), "DEPARTURE_REMINDER")).isZero();
        assertThat(notifications(loner.id(), "DEPARTURE_REMINDER")).isZero();

        // A ride first seen 10 minutes out gets only the 15-minute reminder.
        TestUser host2 = student("rmhost2", "MALE");
        TestUser rider2 = student("rmrider2", "FEMALE");
        UUID late = createRide(host2, TAMBARAM, POTHERI, 2);
        postJson("/api/v1/requests/" + request(rider2, late, TAMBARAM, POTHERI) + "/accept", host2.token(), null, 200);
        setDeparture(late, now.plus(Duration.ofMinutes(10)));
        rideService.sendDepartureReminders();
        assertThat(jdbc.queryForList("select dedupe_key from notifications where user_id = ? and type = 'DEPARTURE_REMINDER'",
                String.class, rider2.id())).containsExactly("REMINDER_15:" + late);
    }
}
