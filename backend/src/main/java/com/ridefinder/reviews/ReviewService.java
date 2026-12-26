package com.ridefinder.reviews;

import com.ridefinder.common.ApiException;
import com.ridefinder.common.PageResponse;
import com.ridefinder.notifications.NotificationService;
import com.ridefinder.requests.Participant;
import com.ridefinder.requests.ParticipantRepository;
import com.ridefinder.requests.ParticipantStatus;
import com.ridefinder.rides.Ride;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.rides.RideStatus;
import com.ridefinder.users.User;
import com.ridefinder.users.UserMapper;
import com.ridefinder.users.UserRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Post-ride ratings. Rules (all enforced here and by DB constraints): the ride must be COMPLETED; reviewer and
 * reviewee must both have travelled on it (host or completed rider); one review per (ride, reviewer, reviewee);
 * reviews cannot be edited by users (only hidden by moderators).
 */
@Service
public class ReviewService {
    private final ReviewRepository reviews;
    private final RideRepository rides;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final UserMapper userMapper;
    private final NotificationService notifications;

    public ReviewService(ReviewRepository reviews, RideRepository rides, ParticipantRepository participants,
                         UserRepository users, UserMapper userMapper, NotificationService notifications) {
        this.reviews = reviews;
        this.rides = rides;
        this.participants = participants;
        this.users = users;
        this.userMapper = userMapper;
        this.notifications = notifications;
    }

    public record CreateReviewRequest(@NotNull UUID revieweeId, @Min(1) @Max(5) int rating, @Size(max = 500) String comment) {}

    public record ReviewDto(UUID id, UUID rideId, UUID reviewerId, String reviewerName, String reviewerAvatarUrl,
                            UUID revieweeId, String revieweeName, int rating, String comment, boolean hidden,
                            Instant createdAt) {}

    public record ReviewTargetDto(UUID userId, String fullName, String avatarUrl, String role, boolean reviewed) {}

    @Transactional(readOnly = true)
    public List<ReviewTargetDto> targets(UUID rideId, UUID userId) {
        Ride ride = rides.findWithHost(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        Set<UUID> travellers = travellers(ride);
        if (!travellers.contains(userId)) throw ApiException.forbidden("Only people who travelled on this ride can review it.");
        Set<UUID> done = new HashSet<>(reviews.revieweesByReviewer(rideId, userId));
        List<ReviewTargetDto> out = new java.util.ArrayList<>();
        if (!ride.isHost(userId)) {
            User h = ride.getHost();
            out.add(new ReviewTargetDto(h.getId(), h.getFullName(), userMapper.avatarUrl(h.getAvatarPath()), "HOST", done.contains(h.getId())));
        }
        for (Participant p : participants.findActiveByRide(rideId)) {
            if (p.getStatus() != ParticipantStatus.COMPLETED || p.getUser().getId().equals(userId)) continue;
            User u = p.getUser();
            out.add(new ReviewTargetDto(u.getId(), u.getFullName(), userMapper.avatarUrl(u.getAvatarPath()), "RIDER", done.contains(u.getId())));
        }
        return out;
    }

    @Transactional
    public ReviewDto create(UUID rideId, UUID reviewerId, CreateReviewRequest req) {
        Ride ride = rides.findWithHost(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw ApiException.conflict("RIDE_NOT_COMPLETED", "You can review only after the ride is completed.");
        }
        Set<UUID> travellers = travellers(ride);
        if (!travellers.contains(reviewerId)) throw ApiException.forbidden("Only people who travelled on this ride can review it.");
        if (reviewerId.equals(req.revieweeId())) throw ApiException.badRequest("SELF_REVIEW", "You can't review yourself.");
        if (!travellers.contains(req.revieweeId())) throw ApiException.badRequest("NOT_A_TRAVELLER", "That person didn't travel on this ride.");
        if (reviews.existsByRideIdAndReviewerIdAndRevieweeId(rideId, reviewerId, req.revieweeId())) {
            throw ApiException.conflict("ALREADY_REVIEWED", "You already reviewed this person for this ride.");
        }
        User reviewer = users.getReferenceById(reviewerId);
        User reviewee = users.findById(req.revieweeId()).orElseThrow(() -> ApiException.notFound("User"));
        Review r = new Review();
        r.setRideId(rideId);
        r.setReviewer(reviewer);
        r.setReviewee(reviewee);
        r.setRating((short) req.rating());
        r.setComment(req.comment() == null || req.comment().isBlank() ? null : req.comment().trim());
        reviews.saveAndFlush(r);
        reviewee.setRatingSum(reviewee.getRatingSum() + req.rating());
        reviewee.setRatingCount(reviewee.getRatingCount() + 1);
        notifications.notify(reviewee.getId(), "REVIEW_RECEIVED", "You received a new rating",
                "Someone rated your ride to " + ride.getDestinationName() + " " + req.rating() + "/5.",
                "/profile", rideId, "REVIEW:" + r.getId(), NotificationService.Channel.IN_APP);
        return toDto(r);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewDto> forUser(UUID userId, int page, int size) {
        return PageResponse.of(reviews.visibleFor(userId, PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)))), this::toDto);
    }

    /** Hidden reviews no longer count towards the average. */
    @Transactional
    public ReviewDto setHidden(UUID reviewId, boolean hidden) {
        Review r = reviews.findById(reviewId).orElseThrow(() -> ApiException.notFound("Review"));
        if (r.isHidden() != hidden) {
            User u = r.getReviewee();
            int delta = hidden ? -1 : 1;
            u.setRatingSum(u.getRatingSum() + delta * r.getRating());
            u.setRatingCount(Math.max(0, u.getRatingCount() + delta));
            r.setHidden(hidden);
        }
        return toDto(r);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewDto> adminList(int page, int size) {
        return PageResponse.of(reviews.adminList(PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))), this::toDto);
    }

    private Set<UUID> travellers(Ride ride) {
        Set<UUID> set = new HashSet<>();
        set.add(ride.getHost().getId());
        participants.findActiveByRide(ride.getId()).stream()
                .filter(p -> p.getStatus() == ParticipantStatus.COMPLETED)
                .forEach(p -> set.add(p.getUser().getId()));
        return set;
    }

    ReviewDto toDto(Review r) {
        User a = r.getReviewer();
        User b = r.getReviewee();
        return new ReviewDto(r.getId(), r.getRideId(), a.getId(), a.getFullName(), userMapper.avatarUrl(a.getAvatarPath()),
                b.getId(), b.getFullName(), r.getRating(), r.getComment(), r.isHidden(), r.getCreatedAt());
    }
}
