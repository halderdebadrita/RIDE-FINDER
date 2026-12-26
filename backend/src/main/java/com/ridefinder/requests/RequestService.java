package com.ridefinder.requests;

import com.ridefinder.chat.ChatService;
import com.ridefinder.common.ApiException;
import com.ridefinder.common.AppProperties;
import com.ridefinder.common.GeoUtils;
import com.ridefinder.fares.FareService;
import com.ridefinder.matching.MatchEligibility;
import com.ridefinder.notifications.NotificationService;
import com.ridefinder.notifications.NotificationService.Channel;
import com.ridefinder.rides.Ride;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.rides.RideService;
import com.ridefinder.rides.RideStatus;
import com.ridefinder.safety.BlockedUserRepository;
import com.ridefinder.security.UserAuthenticator;
import com.ridefinder.users.User;
import com.ridefinder.users.UserMapper;
import com.ridefinder.users.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Join-request workflow and seat management. Every seat-changing operation locks the ride row
 * ({@code SELECT ... FOR UPDATE}) first, so concurrent accepts/cancellations are serialised by PostgreSQL. The
 * {@code chk_rides_seats} constraint and partial unique indexes act as a final safety net.
 */
@Service
public class RequestService {
    private final RideRepository rides;
    private final RideRequestRepository requests;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final BlockedUserRepository blocks;
    private final FareService fares;
    private final ChatService chat;
    private final NotificationService notifications;
    private final UserMapper userMapper;
    private final UserAuthenticator authenticator;
    private final AppProperties props;
    private final Clock clock;

    public RequestService(RideRepository rides, RideRequestRepository requests, ParticipantRepository participants,
                          UserRepository users, BlockedUserRepository blocks, FareService fares, ChatService chat,
                          NotificationService notifications, UserMapper userMapper, UserAuthenticator authenticator,
                          AppProperties props, Clock clock) {
        this.rides = rides;
        this.requests = requests;
        this.participants = participants;
        this.users = users;
        this.blocks = blocks;
        this.fares = fares;
        this.chat = chat;
        this.notifications = notifications;
        this.userMapper = userMapper;
        this.authenticator = authenticator;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public RequestDtos.JoinRequestDto create(UUID rideId, UUID riderId, RequestDtos.CreateJoinRequest req) {
        Ride ride = rides.findByIdForUpdate(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        User rider = users.findById(riderId).orElseThrow(() -> ApiException.notFound("User"));
        boolean blocked = blocks.eitherBlocked(ride.getHost().getId(), riderId);
        boolean womenEligible = RideService.womenEligible(rider);
        if ((ride.isWomenOnly() && !womenEligible) || blocked) {
            throw ApiException.notFound("Ride"); // do not reveal women-only/blocked rides
        }
        MatchEligibility.check(new MatchEligibility.Context(ride.getStatus(), ride.getSeatsAvailable(), 1,
                ride.isWomenOnly(), womenEligible, ride.isHost(riderId), false,
                ride.getDepartureTime().isBefore(clock.instant()))).ifPresent(reason -> {
            throw ApiException.conflict("NOT_ELIGIBLE", reason);
        });
        if (participants.isMember(rideId, riderId)) {
            throw ApiException.conflict("ALREADY_MEMBER", "You are already on this ride.");
        }
        if (requests.findActive(rideId, riderId).isPresent()) {
            throw ApiException.conflict("DUPLICATE_REQUEST", "You already have a pending request for this ride.");
        }

        // Never trust client geometry: locate the rider's points on the stored route in PostGIS.
        RideRepository.MatchRow loc = rides.locateOnRoute(rideId, req.pickup().location().lat(), req.pickup().location().lng(),
                req.dropoff().location().lat(), req.dropoff().location().lng()).orElseThrow(() -> ApiException.notFound("Ride"));
        if (loc.getDropoffFraction() - loc.getPickupFraction() <= 0.02) {
            throw ApiException.badRequest("ROUTE_MISMATCH", "This ride doesn't travel from your pickup towards your destination.");
        }
        if (loc.getPickupGapM() > props.matching().maxPickupGapM()) {
            throw ApiException.badRequest("ROUTE_MISMATCH", String.format(Locale.ROOT,
                    "Your pickup is %.1f km from the ride's route.", loc.getPickupGapM() / 1000));
        }
        if (loc.getDropoffGapM() > props.matching().maxDropoffGapM()) {
            throw ApiException.badRequest("ROUTE_MISMATCH", String.format(Locale.ROOT,
                    "Your destination is %.1f km from the ride's route.", loc.getDropoffGapM() / 1000));
        }

        RideRequest q = new RideRequest();
        q.setRide(ride);
        q.setRider(rider);
        q.setPickupName(req.pickup().name().trim());
        q.setPickupPoint(GeoUtils.point(req.pickup().location()));
        q.setDropoffName(req.dropoff().name().trim());
        q.setDropoffPoint(GeoUtils.point(req.dropoff().location()));
        q.setPickupFraction(clamp(loc.getPickupFraction()));
        q.setDropoffFraction(clamp(loc.getDropoffFraction()));
        q.setMessage(req.message() == null || req.message().isBlank() ? null : req.message().trim());
        requests.saveAndFlush(q);

        notifications.notify(ride.getHost().getId(), "JOIN_REQUEST", "New join request",
                rider.getFullName() + " wants to join your ride to " + ride.getDestinationName()
                        + " (" + q.getPickupName() + " to " + q.getDropoffName() + ").",
                "/rides/" + rideId + "/requests", rideId, null, Channel.IN_APP_AND_EMAIL);
        return toDto(q, ride);
    }

    @Transactional(readOnly = true)
    public List<RequestDtos.JoinRequestDto> forRide(UUID rideId, UUID userId) {
        Ride ride = rides.findWithHost(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        if (!ride.isHost(userId)) throw new ApiException(HttpStatus.FORBIDDEN, "NOT_HOST", "Only the host can view join requests.");
        return requests.findByRide(rideId).stream().map(q -> toDto(q, ride)).toList();
    }

    @Transactional
    public RequestDtos.JoinRequestDto accept(UUID requestId, UUID hostId) {
        RideRequest peek = requests.findById(requestId).orElseThrow(() -> ApiException.notFound("Request"));
        // Lock order: ride first, then request - the same order every writer uses, so no deadlocks.
        Ride ride = rides.findByIdForUpdate(peek.getRide().getId()).orElseThrow(() -> ApiException.notFound("Ride"));
        RideRequest q = requests.findByIdForUpdate(requestId).orElseThrow(() -> ApiException.notFound("Request"));
        if (!ride.isHost(hostId)) throw new ApiException(HttpStatus.FORBIDDEN, "NOT_HOST", "Only the host can accept requests.");
        if (q.getStatus() != RequestStatus.PENDING) {
            throw ApiException.conflict("INVALID_TRANSITION", "This request is already " + q.getStatus().name().toLowerCase(Locale.ROOT) + ".");
        }
        if (ride.getStatus() != RideStatus.OPEN || ride.getSeatsAvailable() < 1) {
            throw ApiException.conflict("RIDE_FULL", "No seats left. Increase seats or reject this request.");
        }
        User rider = q.getRider();
        if (!authenticator.isActive(rider)) throw ApiException.conflict("RIDER_UNAVAILABLE", "This student can't join rides right now.");
        if (blocks.eitherBlocked(hostId, rider.getId())) throw ApiException.conflict("RIDER_UNAVAILABLE", "You can't accept a blocked user.");

        Instant now = clock.instant();
        q.setStatus(RequestStatus.ACCEPTED);
        q.setDecidedAt(now);
        Participant p = new Participant();
        p.setRide(ride);
        p.setUser(rider);
        p.setRequestId(q.getId());
        p.setPickupName(q.getPickupName());
        p.setDropoffName(q.getDropoffName());
        p.setPickupFraction(q.getPickupFraction());
        p.setDropoffFraction(q.getDropoffFraction());
        p.setJoinedAt(now);
        participants.save(p);

        ride.setSeatsAvailable(ride.getSeatsAvailable() - 1);
        if (ride.getSeatsAvailable() == 0) ride.setStatus(RideStatus.FULL);
        rides.saveAndFlush(ride);

        chat.postSystem(ride.getId(), rider.getFullName() + " joined the ride (" + q.getPickupName() + " to " + q.getDropoffName() + ").");
        notifications.notify(rider.getId(), "REQUEST_ACCEPTED", "You're in!",
                ride.getHost().getFullName() + " accepted your request for the ride to " + ride.getDestinationName()
                        + " on " + RideService.formatTime(ride.getDepartureTime()) + ". The group chat is now open.",
                "/rides/" + ride.getId(), ride.getId(), "ACCEPTED:" + q.getId(), Channel.IN_APP_AND_EMAIL);
        return toDto(q, ride);
    }

    @Transactional
    public RequestDtos.JoinRequestDto reject(UUID requestId, UUID hostId, String note) {
        RideRequest q = requests.findByIdForUpdate(requestId).orElseThrow(() -> ApiException.notFound("Request"));
        Ride ride = q.getRide();
        if (!ride.isHost(hostId)) throw new ApiException(HttpStatus.FORBIDDEN, "NOT_HOST", "Only the host can reject requests.");
        if (q.getStatus() != RequestStatus.PENDING) {
            throw ApiException.conflict("INVALID_TRANSITION", "Only pending requests can be rejected.");
        }
        q.setStatus(RequestStatus.REJECTED);
        q.setDecisionNote(note == null || note.isBlank() ? null : note.trim());
        q.setDecidedAt(clock.instant());
        notifications.notify(q.getRider().getId(), "REQUEST_REJECTED", "Request declined",
                "Your request for the ride to " + ride.getDestinationName() + " was declined. Try another match.",
                "/discover", ride.getId(), "REJECTED:" + q.getId(), Channel.IN_APP);
        return toDto(q, ride);
    }

    @Transactional
    public RequestDtos.JoinRequestDto withdraw(UUID requestId, UUID riderId) {
        RideRequest q = requests.findByIdForUpdate(requestId).orElseThrow(() -> ApiException.notFound("Request"));
        if (!q.getRider().getId().equals(riderId)) throw ApiException.notFound("Request");
        if (q.getStatus() != RequestStatus.PENDING) {
            throw ApiException.conflict("INVALID_TRANSITION", "Only pending requests can be withdrawn. To leave a confirmed ride, cancel your seat.");
        }
        q.setStatus(RequestStatus.WITHDRAWN);
        q.setDecidedAt(clock.instant());
        return toDto(q, q.getRide());
    }

    /** A confirmed rider gives up their seat before the ride starts. */
    @Transactional
    public void leave(UUID rideId, UUID riderId) {
        Ride ride = rides.findByIdForUpdate(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        Participant p = participants.findActive(rideId, riderId)
                .filter(x -> x.getStatus() == ParticipantStatus.CONFIRMED)
                .orElseThrow(() -> ApiException.conflict("NOT_A_PARTICIPANT", "You don't have a seat on this ride."));
        if (!ride.isActive()) throw ApiException.conflict("INVALID_TRANSITION", "You can't leave a ride that has started or ended.");
        Instant now = clock.instant();
        p.setStatus(ParticipantStatus.CANCELLED);
        p.setLeftAt(now);
        requests.findById(p.getRequestId()).ifPresent(q -> {
            q.setStatus(RequestStatus.WITHDRAWN);
            q.setDecidedAt(now);
        });
        ride.setSeatsAvailable(Math.min(ride.getTotalSeats(), ride.getSeatsAvailable() + 1));
        if (ride.getStatus() == RideStatus.FULL) ride.setStatus(RideStatus.OPEN);
        User rider = p.getUser();
        rider.setRidesCancelled(rider.getRidesCancelled() + 1);
        chat.postSystem(rideId, rider.getFullName() + " left the ride.");
        notifications.notify(ride.getHost().getId(), "RIDER_LEFT", "A rider left your ride",
                rider.getFullName() + " gave up their seat on your ride to " + ride.getDestinationName() + ". The seat is open again.",
                "/rides/" + rideId, rideId, null, Channel.IN_APP_AND_EMAIL);
    }

    private RequestDtos.JoinRequestDto toDto(RideRequest q, Ride ride) {
        User u = q.getRider();
        RequestDtos.RiderDto rider = new RequestDtos.RiderDto(u.getId(), u.getFullName(), userMapper.avatarUrl(u.getAvatarPath()),
                u.getVerificationLevel(), u.averageRating(), u.getRatingCount(), u.getRidesCompleted(),
                Math.round(u.reliability() * 100) / 100.0, u.getDepartment());
        double km = ride.getRouteDistanceM() * (q.getDropoffFraction() - q.getPickupFraction()) / 1000.0;
        int quote = fares.quote(ride, q.getStatus() == RequestStatus.ACCEPTED
                        ? participants.findActiveByRide(ride.getId()).stream().filter(x -> !x.getUser().getId().equals(u.getId())).toList()
                        : participants.findActiveByRide(ride.getId()),
                u.getId(), q.getPickupFraction(), q.getDropoffFraction());
        return new RequestDtos.JoinRequestDto(q.getId(), ride.getId(), rider, q.getPickupName(), q.getDropoffName(),
                Math.round(km * 10) / 10.0, quote, q.getMessage(), q.getStatus(), q.getDecisionNote(), q.getCreatedAt(), q.getDecidedAt());
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
