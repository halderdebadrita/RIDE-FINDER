package com.ridefinder.rides;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Time-driven ride housekeeping: departure reminders and closing rides whose departure is long past.
 * Each ride is handled in its own transaction under a row lock, so a failure on one ride never blocks the rest.
 * Disable with {@code app.jobs.enabled=false} (the test profile does, and drives {@link #expireStaleRides()} directly).
 */
@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class RideLifecycleJobs {
    private static final Logger log = LoggerFactory.getLogger(RideLifecycleJobs.class);
    private final RideService rides;
    private final RideRepository repo;
    private final Clock clock;
    private final Duration activeGrace;
    private final Duration inProgressGrace;

    public RideLifecycleJobs(RideService rides, RideRepository repo, Clock clock,
                             @Value("${app.rides.expire-after:PT6H}") Duration activeGrace,
                             @Value("${app.rides.close-in-progress-after:PT12H}") Duration inProgressGrace) {
        this.rides = rides;
        this.repo = repo;
        this.clock = clock;
        this.activeGrace = activeGrace;
        this.inProgressGrace = inProgressGrace;
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT30S")
    public void departureReminders() {
        try {
            int n = rides.sendDepartureReminders();
            if (n > 0) log.info("Sent {} departure reminders", n);
        } catch (Exception e) {
            log.warn("Departure reminders failed: {}", e.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT2M")
    public int expireStaleRides() {
        Instant now = clock.instant();
        Instant activeCutoff = now.minus(activeGrace);
        Instant inProgressCutoff = now.minus(inProgressGrace);
        int changed = 0;
        for (UUID id : repo.findActiveIdsDepartedBefore(activeCutoff)) changed += tryExpire(id, activeCutoff, inProgressCutoff);
        for (UUID id : repo.findInProgressIdsDepartedBefore(inProgressCutoff)) changed += tryExpire(id, activeCutoff, inProgressCutoff);
        if (changed > 0) log.info("Closed {} stale rides", changed);
        return changed;
    }

    private int tryExpire(UUID id, Instant activeCutoff, Instant inProgressCutoff) {
        try {
            return rides.expireIfStale(id, activeCutoff, inProgressCutoff) ? 1 : 0;
        } catch (Exception e) {
            log.warn("Could not close stale ride {}: {}", id, e.getMessage());
            return 0;
        }
    }
}
