package com.ridefinder.rides;

import com.ridefinder.chat.ChatService;
import com.ridefinder.common.ApiException;
import com.ridefinder.common.GeoUtils;
import com.ridefinder.common.PageResponse;
import com.ridefinder.common.Place;
import com.ridefinder.fares.FareService;
import com.ridefinder.matching.MatchEligibility;
import com.ridefinder.notifications.NotificationService;
import com.ridefinder.notifications.NotificationService.Channel;
import com.ridefinder.requests.Participant;
import com.ridefinder.requests.ParticipantRepository;
import com.ridefinder.requests.ParticipantStatus;
import com.ridefinder.requests.RequestStatus;
import com.ridefinder.requests.RideRequest;
import com.ridefinder.requests.RideRequestRepository;
import com.ridefinder.reviews.ReviewRepository;
import com.ridefinder.routing.RouteResult;
import com.ridefinder.routing.RoutingService;
import com.ridefinder.safety.BlockedUserRepository;
import com.ridefinder.users.Gender;
import com.ridefinder.users.User;
import com.ridefinder.users.UserMapper;
import com.ridefinder.users.UserPreferences;
import com.ridefinder.users.UserPreferencesRepository;
import com.ridefinder.users.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Ride publishing, visibility rules and the ride lifecycle state machine. */
@Service
public class RideService {
    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH).withZone(IST);
    private static final Duration MAX_ADVANCE = Duration.ofDays(60);
    private static final Duration START_WINDOW = Duration.ofMinutes(90);
    private static final Duration HOST_OVERLAP = Duration.ofMinutes(60);
    private static final int MIN_ROUTE_M = 500;

    private final RideRepository rides;
    private final RideRequestRepository requests;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final UserPreferencesRepository preferences;
    private final BlockedUserRepository blocks;
    private final ReviewRepository reviews;
    private final RoutingService routing;
    private final FareService fares;
    private final ChatService chat;
    private final NotificationService notifications;
    private final RideViews views;
    private final UserMapper userMapper;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public RideService(RideRepository rides, RideRequestRepository requests, ParticipantRepository participants,
                       UserRepository users, UserPreferencesRepository preferences, BlockedUserRepository blocks,
                       ReviewRepository reviews, RoutingService routing, FareService fares, ChatService chat,
                       NotificationService notifications, RideViews views, UserMapper userMapper,
                       ApplicationEventPublisher events, Clock clock) {
        this.rides = rides;
        this.requests = requests;
        this.participants = participants;
        this.users = users;
        this.preferences = preferences;
        this.blocks = blocks;
        this.reviews = reviews;
        this.routing = routing;
        this.fares = fares;
        this.chat = chat;
        this.notifications = notifications;
        this.views = views;
        this.userMapper = userMapper;
        this.events = events;
        this.clock = clock;
    }

    public static boolean womenEligible(User u) {
        return u.getGender() == Gender.FEMALE;
    }

    public static String formatTime(Instant t) {
        return TIME_FMT.format(t);
    }

    // ------------------------------------------------------------------ publishing

    @Transactional
    public RideDtos.RideDetailDto create(UUID hostId, RideDtos.CreateRideRequest req) {
        User host = users.findById(hostId).orElseThrow(() -> ApiException.notFound("User"));
        Instant now = clock.instant();
        validateDeparture(req.departureTime(), now);
        if (req.womenOnly() && !womenEligible(host)) {
            throw ApiException.badRequest("WOMEN_ONLY_NOT_ALLOWED",
                    "Only students whose profile lists them as women can host women-only rides. Update your profile first.");
        }
        if (rides.hostHasRideBetween(hostId, req.departureTime().minus(HOST_OVERLAP), req.departureTime().plus(HOST_OVERLAP), null)) {
            throw ApiException.conflict("OVERLAPPING_RIDE", "You already have a ride within an hour of this time.");
        }
        Ride r = new Ride();
        r.setHost(host);
        applyRoute(r, req.origin(), req.destination());
        r.setDepartureTime(req.departureTime());
        r.setFlexibilityMinutes(req.flexibilityMinutes());
        r.setTotalSeats(req.totalSeats());
        r.setSeatsAvailable(req.totalSeats());
        r.setVehicleType(req.vehicleType());
        r.setEstimatedFare(req.estimatedFare());
        r.setNotes(blankToNull(req.notes()));
        r.setPickupNotes(blankToNull(req.pickupNotes()));
        r.setWomenOnly(req.womenOnly());
        r.setLuggageAllowed(req.luggageAllowed() == null || req.luggageAllowed());
        r.setNoSmoking(req.noSmoking() == null || req.noSmoking());
        r.setStatus(RideStatus.OPEN);
        rides.saveAndFlush(r);
        chat.postSystem(r.getId(), host.getFullName() + " published this ride.");
        events.publishEvent(new RidePublishedEvent(r.getId()));
        return detail(r.getId(), hostId);
    }

    private void applyRoute(Ride r, Place origin, Place destination) {
        if (GeoUtils.haversineM(origin.location(), destination.location()) < MIN_ROUTE_M) {
            throw ApiException.badRequest("ROUTE_TOO_SHORT", "Start and destination are too close together.");
        }
        RouteResult route = routing.route(origin.location(), destination.location());
        r.setOriginName(origin.name().trim());
        r.setOriginPoint(GeoUtils.point(origin.location()));
        r.setDestinationName(destination.name().trim());
        r.setDestinationPoint(GeoUtils.point(destination.location()));
        r.setRoute(GeoUtils.lineString(route.geometry()));
        r.setRouteDistanceM((int) Math.max(1, Math.round(route.distanceM())));
        r.setRouteDurationS((int) Math.max(1, Math.round(route.durationS())));
        r.setRouteSource(route.source().name());
    }

    private void validateDeparture(Instant departure, Instant now) {
        if (departure.isBefore(now.plus(Duration.ofMinutes(5)))) {
            throw ApiException.badRequest("DEPARTURE_IN_PAST", "Departure must be at least 5 minutes from now.");
        }
        if (departure.isAfter(now.plus(MAX_ADVANCE))) {
            throw ApiException.badRequest("DEPARTURE_TOO_FAR", "Rides can be published up to 60 days ahead.");
        }
    }

    @Transactional
    public RideDtos.RideDetailDto update(UUID rideId, UUID userId, RideDtos.UpdateRideRequest req) {
        Ride r = rides.findByIdForUpdate(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        requireHost(r, userId);
        if (!r.isActive()) throw ApiException.conflict("RIDE_NOT_EDITABLE", "Only open or full rides can be edited.");
        List<Participant> active = participants.findActiveByRide(rideId);
        long pending = requests.countPending(rideId);
        boolean hasRiders = !active.isEmpty();
        StringBuilder changes = new StringBuilder();

        if (req.origin() != null || req.destination() != null) {
            if (hasRiders || pending > 0) {
                throw ApiException.conflict("ROUTE_LOCKED", "The route cannot change once riders have requested or joined. Cancel and re-post instead.");
            }
            Place origin = req.origin() != null ? req.origin() : new Place(r.getOriginName(), GeoUtils.latLng(r.getOriginPoint()));
            Place dest = req.destination() != null ? req.destination() : new Place(r.getDestinationName(), GeoUtils.latLng(r.getDestinationPoint()));
            applyRoute(r, origin, dest);
        }
        if (req.departureTime() != null && !req.departureTime().equals(r.getDepartureTime())) {
            validateDeparture(req.departureTime(), clock.instant());
            if (rides.hostHasRideBetween(userId, req.departureTime().minus(HOST_OVERLAP), req.departureTime().plus(HOST_OVERLAP), rideId)) {
                throw ApiException.conflict("OVERLAPPING_RIDE", "You already have another ride within an hour of that time.");
            }
            r.setDepartureTime(req.departureTime());
            changes.append("departure moved to ").append(formatTime(req.departureTime())).append("; ");
        }
        if (req.flexibilityMinutes() != null) r.setFlexibilityMinutes(req.flexibilityMinutes());
        if (req.totalSeats() != null && req.totalSeats() != r.getTotalSeats()) {
            int taken = active.size();
            if (req.totalSeats() < taken) {
                throw ApiException.conflict("SEATS_BELOW_CONFIRMED", "You already have " + taken + " confirmed riders.");
            }
            r.setTotalSeats(req.totalSeats());
            r.setSeatsAvailable(req.totalSeats() - taken);
            r.setStatus(r.getSeatsAvailable() == 0 ? RideStatus.FULL : RideStatus.OPEN);
            changes.append("seats now ").append(req.totalSeats()).append("; ");
        }
        if (req.vehicleType() != null) r.setVehicleType(req.vehicleType());
        if (req.estimatedFare() != null && req.estimatedFare() != r.getEstimatedFare()) {
            r.setEstimatedFare(req.estimatedFare());
            changes.append("estimated fare now Rs ").append(req.estimatedFare()).append("; ");
        }
        if (req.notes() != null) r.setNotes(blankToNull(req.notes()));
        if (req.pickupNotes() != null) r.setPickupNotes(blankToNull(req.pickupNotes()));
        if (req.luggageAllowed() != null) r.setLuggageAllowed(req.luggageAllowed());
        if (req.noSmoking() != null) r.setNoSmoking(req.noSmoking());
        if (req.womenOnly() != null && req.womenOnly() != r.isWomenOnly()) {
            if (req.womenOnly()) {
                if (!womenEligible(r.getHost())) throw ApiException.badRequest("WOMEN_ONLY_NOT_ALLOWED", "Only women can host women-only rides.");
                if (hasRiders || pending > 0) throw ApiException.conflict("WOMEN_ONLY_LOCKED", "Women-only can only be enabled before anyone requests to join.");
            }
            r.setWomenOnly(req.womenOnly());
        }
        if (!changes.isEmpty()) {
            String summary = changes.substring(0, changes.length() - 2);
            chat.postSystem(rideId, "Ride updated: " + summary + ".");
            for (Participant p : active) {
                notifications.notify(p.getUser().getId(), "RIDE_UPDATED", "Ride details changed",
                        r.getHost().getFullName() + " updated the ride to " + r.getDestinationName() + ": " + summary + ".",
                        "/rides/" + rideId, rideId, null, Channel.IN_APP_AND_EMAIL);
            }
        }
        return detail(rideId, userId);
    }

    // ------------------------------------------------------------------ lifecycle

    @Transactional
    public RideDtos.RideDetailDto cancel(UUID rideId, UUID userId, String reason, boolean byAdmin) {
        Ride r = rides.findByIdForUpdate(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        if (!byAdmin) requireHost(r, userId);
        if (!r.isActive()) throw ApiException.conflict("INVALID_TRANSITION", "Only open or full rides can be cancelled.");
        Instant now = clock.instant();
        List<Participant> active = participants.findActiveByRide(rideId);
        r.setStatus(RideStatus.CANCELLED);
        r.setCancelledAt(now);
        r.setCancelReason(blankToNull(reason));
        for (RideRequest q : requests.findPending(rideId)) {
            q.setStatus(RequestStatus.REJECTED);
            q.setDecisionNote("Ride cancelled");
            q.setDecidedAt(now);
            notifications.notify(q.getRider().getId(), "RIDE_CANCELLED", "Ride cancelled",
                    "The ride to " + r.getDestinationName() + " on " + formatTime(r.getDepartureTime()) + " was cancelled.",
                    "/rides/" + rideId, rideId, "RIDE_CANCELLED:" + rideId, Channel.IN_APP);
        }
        for (Participant p : active) {
            p.setStatus(ParticipantStatus.CANCELLED);
            p.setLeftAt(now);
            notifications.notify(p.getUser().getId(), "RIDE_CANCELLED", "Your ride was cancelled",
                    (byAdmin ? "A moderator" : r.getHost().getFullName()) + " cancelled the ride to " + r.getDestinationName()
                            + " on " + formatTime(r.getDepartureTime()) + (reason == null || reason.isBlank() ? "." : ": " + reason.trim()),
                    "/rides/" + rideId, rideId, "RIDE_CANCELLED:" + rideId, Channel.IN_APP_AND_EMAIL);
        }
        if (!active.isEmpty() && !byAdmin) {
            r.getHost().setRidesCancelled(r.getHost().getRidesCancelled() + 1);
        }
        chat.postSystem(rideId, byAdmin ? "This ride was cancelled by a moderator." : "The host cancelled this ride.");
        return detail(rideId, userId);
    }

    @Transactional
    public RideDtos.RideDetailDto start(UUID rideId, UUID userId) {
        Ride r = rides.findByIdForUpdate(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        requireHost(r, userId);
        if (!r.isActive()) throw ApiException.conflict("INVALID_TRANSITION", "Only open or full rides can be started.");
        Instant now = clock.instant();
        if (now.isBefore(r.getDepartureTime().minus(START_WINDOW))) {
            throw ApiException.conflict("TOO_EARLY", "You can start the ride up to 90 minutes before departure.");
        }
        r.setStatus(RideStatus.IN_PROGRESS);
        r.setStartedAt(now);
        for (RideRequest q : requests.findPending(rideId)) {
            q.setStatus(RequestStatus.REJECTED);
            q.setDecisionNote("Ride already started");
            q.setDecidedAt(now);
        }
        for (Participant p : participants.findActiveByRide(rideId)) {
            notifications.notify(p.getUser().getId(), "RIDE_STARTED", "Your ride has started",
                    "The ride to " + r.getDestinationName() + " is under way. Share your trip with someone you trust.",
                    "/rides/" + rideId, rideId, "RIDE_STARTED:" + rideId, Channel.IN_APP);
        }
        chat.postSystem(rideId, "The ride has started. Travel safe!");
        return detail(rideId, userId);
    }

    @Transactional
    public RideDtos.RideDetailDto complete(UUID rideId, UUID userId) {
        Ride r = rides.findByIdForUpdate(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        requireHost(r, userId);
        if (r.getStatus() != RideStatus.IN_PROGRESS) {
            throw ApiException.conflict("INVALID_TRANSITION", "Start the ride before completing it.");
        }
        finish(r, clock.instant());
        chat.postSystem(rideId, "The ride is complete. Don't forget to leave a review.");
        return detail(rideId, userId);
    }

    /** Marks a ride completed, credits everyone aboard and asks them for reviews. */
    private void finish(Ride r, Instant now) {
        UUID rideId = r.getId();
        r.setStatus(RideStatus.COMPLETED);
        r.setCompletedAt(now);
        r.getHost().setRidesCompleted(r.getHost().getRidesCompleted() + 1);
        for (Participant p : participants.findActiveByRide(rideId)) {
            p.setStatus(ParticipantStatus.COMPLETED);
            p.getUser().setRidesCompleted(p.getUser().getRidesCompleted() + 1);
            notifications.notify(p.getUser().getId(), "RIDE_COMPLETED", "How was your ride?",
                    "Your ride to " + r.getDestinationName() + " is complete. Rate your co-travellers.",
                    "/rides/" + rideId, rideId, "RIDE_COMPLETED:" + rideId, Channel.IN_APP);
        }
        notifications.notify(r.getHost().getId(), "RIDE_COMPLETED", "Ride completed",
                "Thanks for hosting! Rate your riders to help keep Ride Finder trustworthy.",
                "/rides/" + rideId, rideId, "RIDE_COMPLETED:" + rideId, Channel.IN_APP);
    }

    // ------------------------------------------------------------------ automatic lifecycle (scheduled)

    /**
     * Closes a ride whose departure is long past. A ride nobody joined is cancelled as expired (no penalty for the
     * host); a ride with confirmed riders, or one left in progress, is completed so members can review each other.
     * Re-checks the state under the row lock, so concurrent runs or host actions are safe.
     *
     * @return true if the ride was changed
     */
    @Transactional
    public boolean expireIfStale(UUID rideId, Instant activeCutoff, Instant inProgressCutoff) {
        Ride r = rides.findByIdForUpdate(rideId).orElse(null);
        if (r == null) return false;
        Instant now = clock.instant();
        if (r.getStatus() == RideStatus.IN_PROGRESS && r.getDepartureTime().isBefore(inProgressCutoff)) {
            finish(r, now);
            chat.postSystem(rideId, "This ride was closed automatically. Don't forget to leave a review.");
            return true;
        }
        if (!r.isActive() || !r.getDepartureTime().isBefore(activeCutoff)) return false;
        for (RideRequest q : requests.findPending(rideId)) {
            q.setStatus(RequestStatus.REJECTED);
            q.setDecisionNote("Ride expired");
            q.setDecidedAt(now);
            notifications.notify(q.getRider().getId(), "REQUEST_EXPIRED", "Request expired",
                    "Your request for the ride to " + r.getDestinationName() + " on " + formatTime(r.getDepartureTime())
                            + " expired without an answer.",
                    "/rides/" + rideId, rideId, "REQUEST_EXPIRED:" + q.getId(), Channel.IN_APP);
        }
        if (participants.findActiveByRide(rideId).isEmpty()) {
            r.setStatus(RideStatus.CANCELLED);
            r.setCancelledAt(now);
            r.setCancelReason("Expired: departure time passed");
            notifications.notify(r.getHost().getId(), "RIDE_EXPIRED", "Ride expired",
                    "Your ride to " + r.getDestinationName() + " on " + formatTime(r.getDepartureTime())
                            + " closed automatically because nobody joined.",
                    "/rides/" + rideId, rideId, "RIDE_EXPIRED:" + rideId, Channel.IN_APP);
        } else {
            finish(r, now);
            chat.postSystem(rideId, "This ride was closed automatically after its departure time. Don't forget to leave a review.");
        }
        return true;
    }

    /**
     * Reminds the host and confirmed riders before departure. The 15-minute reminder covers rides departing within
     * 15 minutes; the 60-minute one covers 15-60 minutes, so a late run never sends both. Deduplicated per user.
     *
     * @return number of reminders created
     */
    @Transactional
    public int sendDepartureReminders() {
        Instant now = clock.instant();
        int sent = 0;
        for (Ride r : rides.findActiveDepartingBetween(now, now.plus(Duration.ofMinutes(15)))) {
            sent += remind(r, 15, Channel.IN_APP);
        }
        for (Ride r : rides.findActiveDepartingBetween(now.plus(Duration.ofMinutes(15)), now.plus(Duration.ofMinutes(60)))) {
            sent += remind(r, 60, Channel.IN_APP_AND_EMAIL);
        }
        return sent;
    }

    private int remind(Ride r, int minutes, Channel channel) {
        UUID rideId = r.getId();
        String when = minutes == 15 ? "in about 15 minutes" : "within the hour";
        String place = r.getPickupNotes() == null ? r.getOriginName() : r.getOriginName() + " (" + r.getPickupNotes() + ")";
        int sent = 0;
        List<Participant> aboard = participants.findActiveByRide(rideId);
        if (aboard.isEmpty()) return 0;
        if (notifications.notify(r.getHost().getId(), "DEPARTURE_REMINDER", "Your ride leaves " + when,
                "Ride to " + r.getDestinationName() + " at " + formatTime(r.getDepartureTime()) + " with " + aboard.size()
                        + (aboard.size() == 1 ? " rider" : " riders") + ". Check the group chat for pickup updates.",
                "/rides/" + rideId, rideId, "REMINDER_" + minutes + ":" + rideId, channel)) sent++;
        for (Participant p : aboard) {
            if (notifications.notify(p.getUser().getId(), "DEPARTURE_REMINDER", "Your ride leaves " + when,
                    r.getHost().getFullName() + " leaves from " + place + " at " + formatTime(r.getDepartureTime())
                            + ". Your pickup: " + p.getPickupName() + ".",
                    "/rides/" + rideId, rideId, "REMINDER_" + minutes + ":" + rideId, channel)) sent++;
        }
        return sent;
    }

    // ------------------------------------------------------------------ reading

    /**
     * Ride detail with visibility rules enforced on the server:
     * <ul>
     *   <li>Members (host and confirmed/completed riders) and admins always see the ride, including participants.</li>
     *   <li>Others see only open/full rides that are not women-only (unless eligible) and not involving a block,
     *       and never see participants, phone numbers or the fare split. Anything else answers 404.</li>
     * </ul>
     */
    @Transactional(readOnly = true)
    public RideDtos.RideDetailDto detail(UUID rideId, UUID viewerId) {
        Ride r = rides.findWithHost(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        User viewer = users.findById(viewerId).orElseThrow(() -> ApiException.notFound("User"));
        boolean isHost = r.isHost(viewerId);
        Optional<Participant> membership = participants.findActive(rideId, viewerId);
        boolean isMember = isHost || membership.isPresent();
        Optional<RideRequest> myRequest = isHost ? Optional.empty() : requests.findLatest(rideId, viewerId);
        boolean hasRequestHistory = myRequest.isPresent();
        boolean blocked = !isHost && blocks.eitherBlocked(r.getHost().getId(), viewerId);

        if (!isMember && !viewer.isAdmin()) {
            boolean visible = (r.isActive() || hasRequestHistory)
                    && (!r.isWomenOnly() || womenEligible(viewer) || hasRequestHistory)
                    && !blocked;
            if (!visible) throw ApiException.notFound("Ride");
        }

        RideDtos.ViewerRole role = isHost ? RideDtos.ViewerRole.HOST
                : membership.isPresent() ? RideDtos.ViewerRole.PARTICIPANT
                : myRequest.filter(q -> q.getStatus() == RequestStatus.PENDING).isPresent() ? RideDtos.ViewerRole.REQUESTED
                : viewer.isAdmin() ? RideDtos.ViewerRole.ADMIN : RideDtos.ViewerRole.NONE;

        List<Participant> crew = isMember || viewer.isAdmin() ? participants.findActiveByRide(rideId) : List.of();
        List<RideDtos.ParticipantDto> crewDtos = null;
        RideDtos.FareBreakdownDto fare = null;
        if (isMember || viewer.isAdmin()) {
            Set<UUID> sharePhone = crew.stream().map(p -> p.getUser().getId())
                    .filter(id -> preferences.findById(id).map(UserPreferences::isSharePhoneWithParticipants).orElse(false))
                    .collect(Collectors.toSet());
            boolean viewerIsMember = isMember;
            crewDtos = crew.stream().map(p -> {
                User u = p.getUser();
                return new RideDtos.ParticipantDto(u.getId(), u.getFullName(), userMapper.avatarUrl(u.getAvatarPath()),
                        u.getVerificationLevel(), u.averageRating(), p.getPickupName(), p.getDropoffName(),
                        p.getStatus().name(), viewerIsMember && sharePhone.contains(u.getId()) ? u.getPhone() : null);
            }).toList();
            fare = fares.breakdown(r, crew);
        }

        Optional<String> requestBlock = isHost ? Optional.of("You are hosting this ride.")
                : MatchEligibility.check(new MatchEligibility.Context(r.getStatus(), r.getSeatsAvailable(), 1,
                r.isWomenOnly(), womenEligible(viewer), false, blocked, r.getDepartureTime().isBefore(clock.instant())));
        if (requestBlock.isEmpty() && membership.isPresent()) requestBlock = Optional.of("You are already on this ride.");
        if (requestBlock.isEmpty() && myRequest.filter(q -> q.getStatus() == RequestStatus.PENDING).isPresent()) {
            requestBlock = Optional.of("Your request is waiting for the host.");
        }

        boolean canReview = false;
        if (r.getStatus() == RideStatus.COMPLETED && isMember) {
            Set<UUID> coTravellers = new HashSet<>();
            coTravellers.add(r.getHost().getId());
            crew.stream().filter(p -> p.getStatus() == ParticipantStatus.COMPLETED).forEach(p -> coTravellers.add(p.getUser().getId()));
            coTravellers.remove(viewerId);
            coTravellers.removeAll(reviews.revieweesByReviewer(rideId, viewerId));
            canReview = !coTravellers.isEmpty();
        }

        return new RideDtos.RideDetailDto(views.summary(r), r.getNotes(), r.getPickupNotes(), r.isLuggageAllowed(),
                r.isNoSmoking(), views.route(r), role,
                myRequest.map(q -> new RideDtos.MyRequestDto(q.getId(), q.getStatus().name(), q.getPickupName(),
                        q.getDropoffName(), q.getCreatedAt())).orElse(null),
                crewDtos, fare, isHost ? requests.countPending(rideId) : null, isMember,
                requestBlock.isEmpty(), requestBlock.orElse(null), isMember || viewer.isAdmin() ? r.getCancelReason() : null,
                r.getStartedAt(), r.getCompletedAt(), canReview);
    }

    @Transactional(readOnly = true)
    public PageResponse<RideDtos.RideSummaryDto> browse(UUID viewerId, Instant from, Instant to, VehicleType vehicle,
                                                        int page, int size) {
        User viewer = users.findById(viewerId).orElseThrow(() -> ApiException.notFound("User"));
        Instant start = from == null || from.isBefore(clock.instant()) ? clock.instant() : from;
        Instant end = to == null ? start.plus(Duration.ofDays(30)) : to;
        return PageResponse.of(rides.browse(start, end, vehicle, womenEligible(viewer), viewerId,
                PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)))), views::summary);
    }

    @Transactional(readOnly = true)
    public RideDtos.MyRidesDto myRides(UUID userId) {
        List<RideDtos.RideSummaryDto> hosting = rides.findByHost(userId, PageRequest.of(0, 100)).map(views::summary).getContent();
        List<RideDtos.JoinedRideDto> joined = participants.findByUser(userId).stream()
                .map(p -> new RideDtos.JoinedRideDto(views.summary(p.getRide()), p.getStatus().name(), p.getPickupName(), p.getDropoffName()))
                .toList();
        List<RideDtos.RequestedRideDto> reqs = requests.findByRider(userId).stream()
                .filter(q -> q.getStatus() != RequestStatus.ACCEPTED)
                .map(q -> new RideDtos.RequestedRideDto(q.getId(), q.getStatus().name(), views.summary(q.getRide()),
                        q.getPickupName(), q.getDropoffName(), q.getCreatedAt()))
                .toList();
        return new RideDtos.MyRidesDto(hosting, joined, reqs);
    }

    private static void requireHost(Ride r, UUID userId) {
        if (!r.isHost(userId)) throw new ApiException(HttpStatus.FORBIDDEN, "NOT_HOST", "Only the host can do this.");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
