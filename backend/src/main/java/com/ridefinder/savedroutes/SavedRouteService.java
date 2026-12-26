package com.ridefinder.savedroutes;

import com.ridefinder.common.ApiException;
import com.ridefinder.common.AppProperties;
import com.ridefinder.common.GeoUtils;
import com.ridefinder.common.Place;
import com.ridefinder.notifications.NotificationService;
import com.ridefinder.rides.Ride;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.rides.RideService;
import com.ridefinder.rides.RideStatus;
import com.ridefinder.safety.BlockedUserRepository;
import com.ridefinder.users.User;
import com.ridefinder.users.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class SavedRouteService {
    private static final Logger log = LoggerFactory.getLogger(SavedRouteService.class);
    private static final int MAX_ROUTES = 10;

    private final SavedRouteRepository repo;
    private final RideRepository rides;
    private final UserRepository users;
    private final BlockedUserRepository blocks;
    private final NotificationService notifications;
    private final AppProperties props;

    public SavedRouteService(SavedRouteRepository repo, RideRepository rides, UserRepository users,
                             BlockedUserRepository blocks, NotificationService notifications, AppProperties props) {
        this.repo = repo;
        this.rides = rides;
        this.users = users;
        this.blocks = blocks;
        this.notifications = notifications;
        this.props = props;
    }

    public record SavedRouteRequest(@NotBlank @Size(max = 80) String label, @NotNull @Valid Place origin,
                                    @NotNull @Valid Place destination, @Min(1) @Max(127) int daysOfWeek,
                                    @NotNull LocalTime windowStart, @NotNull LocalTime windowEnd, boolean alertsEnabled) {}

    public record SavedRouteDto(UUID id, String label, Place origin, Place destination, int daysOfWeek,
                                LocalTime windowStart, LocalTime windowEnd, boolean alertsEnabled, Instant createdAt) {}

    @Transactional(readOnly = true)
    public List<SavedRouteDto> list(UUID userId) {
        return repo.findByUserIdOrderByCreatedAtDesc(userId).stream().map(SavedRouteService::toDto).toList();
    }

    @Transactional
    public SavedRouteDto create(UUID userId, SavedRouteRequest req) {
        if (repo.countByUserId(userId) >= MAX_ROUTES) {
            throw ApiException.badRequest("LIMIT_REACHED", "You can save up to " + MAX_ROUTES + " routes.");
        }
        SavedRoute s = new SavedRoute();
        s.setUserId(userId);
        apply(s, req);
        return toDto(repo.save(s));
    }

    @Transactional
    public SavedRouteDto update(UUID userId, UUID id, SavedRouteRequest req) {
        SavedRoute s = owned(userId, id);
        apply(s, req);
        return toDto(s);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        repo.delete(owned(userId, id));
    }

    private SavedRoute owned(UUID userId, UUID id) {
        return repo.findById(id).filter(s -> s.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Saved route"));
    }

    private static void apply(SavedRoute s, SavedRouteRequest req) {
        if (!req.windowEnd().isAfter(req.windowStart())) {
            throw ApiException.badRequest("INVALID_WINDOW", "The time window must end after it starts.");
        }
        s.setLabel(req.label().trim());
        s.setOriginName(req.origin().name().trim());
        s.setOriginPoint(GeoUtils.point(req.origin().location()));
        s.setDestinationName(req.destination().name().trim());
        s.setDestinationPoint(GeoUtils.point(req.destination().location()));
        s.setDaysOfWeek((short) req.daysOfWeek());
        s.setWindowStart(req.windowStart());
        s.setWindowEnd(req.windowEnd());
        s.setAlertsEnabled(req.alertsEnabled());
    }

    static SavedRouteDto toDto(SavedRoute s) {
        return new SavedRouteDto(s.getId(), s.getLabel(), new Place(s.getOriginName(), GeoUtils.latLng(s.getOriginPoint())),
                new Place(s.getDestinationName(), GeoUtils.latLng(s.getDestinationPoint())), s.getDaysOfWeek(),
                s.getWindowStart(), s.getWindowEnd(), s.isAlertsEnabled(), s.getCreatedAt());
    }

    /** True when the departure (in IST) falls on a selected weekday and inside the window, widened by flexibility. */
    public static boolean fitsSchedule(int daysMask, LocalTime start, LocalTime end, Instant departure, int flexMinutes) {
        ZonedDateTime local = departure.atZone(RideService.IST);
        DayOfWeek dow = local.getDayOfWeek();
        if ((daysMask & (1 << (dow.getValue() - 1))) == 0) return false;
        LocalTime t = local.toLocalTime();
        LocalTime from = start.minusMinutes(flexMinutes);
        LocalTime to = end.plusMinutes(flexMinutes);
        if (from.isAfter(start)) from = LocalTime.MIN; // wrapped past midnight
        if (to.isBefore(end)) to = LocalTime.MAX;
        return !t.isBefore(from) && !t.isAfter(to);
    }

    /**
     * Notifies students whose saved routes fit a newly published ride. Idempotent: the notification dedupe key is
     * per (user, ride), so re-runs by the scheduler never produce duplicates.
     */
    @Transactional
    public int alertForRide(UUID rideId) {
        Ride ride = rides.findWithHost(rideId).orElse(null);
        if (ride == null || ride.getStatus() != RideStatus.OPEN) return 0;
        List<SavedRouteRepository.AlertRow> rows = repo.alertCandidates(rideId, props.matching().maxPickupGapM(),
                props.matching().maxDropoffGapM());
        Set<UUID> notified = new HashSet<>();
        int sent = 0;
        for (SavedRouteRepository.AlertRow row : rows) {
            if (notified.contains(row.getUserId())) continue;
            if (row.getDropoffFraction() - row.getPickupFraction() <= 0.02) continue;
            SavedRoute s = repo.findById(row.getSavedRouteId()).orElse(null);
            if (s == null) continue;
            if (!fitsSchedule(s.getDaysOfWeek(), s.getWindowStart(), s.getWindowEnd(), ride.getDepartureTime(), ride.getFlexibilityMinutes())) continue;
            User u = users.findById(row.getUserId()).orElse(null);
            if (u == null || !u.isEmailVerified()) continue;
            if (ride.isWomenOnly() && !RideService.womenEligible(u)) continue;
            if (blocks.eitherBlocked(u.getId(), ride.getHost().getId())) continue;
            boolean created = notifications.notify(u.getId(), "RIDE_ALERT", "A ride matches \"" + s.getLabel() + "\"",
                    ride.getHost().getFullName() + " is going " + ride.getOriginName() + " to " + ride.getDestinationName()
                            + " on " + RideService.formatTime(ride.getDepartureTime()) + " with " + ride.getSeatsAvailable() + " seat(s) left.",
                    "/rides/" + rideId, rideId, "ALERT:" + rideId, NotificationService.Channel.IN_APP_AND_EMAIL);
            notified.add(u.getId());
            if (created) sent++;
        }
        if (sent > 0) log.info("Sent {} saved-route alerts for ride {}", sent, rideId);
        return sent;
    }
}
