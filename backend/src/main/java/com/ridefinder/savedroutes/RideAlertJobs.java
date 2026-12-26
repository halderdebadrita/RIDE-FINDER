package com.ridefinder.savedroutes;

import com.ridefinder.auth.RefreshTokenRepository;
import com.ridefinder.rides.RidePublishedEvent;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Saved-route alerts (event-driven, with a scheduled catch-up sweep) and housekeeping. */
@Component
public class RideAlertJobs {
    private static final Logger log = LoggerFactory.getLogger(RideAlertJobs.class);
    private final SavedRouteService savedRoutes;
    private final RefreshTokenRepository refreshTokens;
    private final EntityManager em;
    private final Clock clock;

    public RideAlertJobs(SavedRouteService savedRoutes, RefreshTokenRepository refreshTokens, EntityManager em, Clock clock) {
        this.savedRoutes = savedRoutes;
        this.refreshTokens = refreshTokens;
        this.em = em;
        this.clock = clock;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRidePublished(RidePublishedEvent event) {
        try {
            savedRoutes.alertForRide(event.rideId());
        } catch (Exception e) {
            log.warn("Saved-route alerting failed for ride {}: {}", event.rideId(), e.getMessage());
        }
    }

    /** Catch-up in case an async alert was lost (e.g. restart right after publishing). Deduplicated per user/ride. */
    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT1M")
    public void sweepRecentRides() {
        @SuppressWarnings("unchecked")
        List<UUID> ids = em.createQuery("select r.id from Ride r where r.status = com.ridefinder.rides.RideStatus.OPEN and r.createdAt > :since")
                .setParameter("since", clock.instant().minus(Duration.ofMinutes(30))).getResultList();
        ids.forEach(id -> {
            try {
                savedRoutes.alertForRide(id);
            } catch (Exception e) {
                log.debug("Sweep failed for {}", id, e);
            }
        });
    }

    @Scheduled(cron = "0 15 3 * * *")
    @Transactional
    public void purgeExpiredTokens() {
        int n = refreshTokens.deleteExpired(Instant.now(clock).minus(Duration.ofDays(1)));
        if (n > 0) log.info("Purged {} expired refresh tokens", n);
    }
}
