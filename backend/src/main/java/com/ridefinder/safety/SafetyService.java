package com.ridefinder.safety;

import com.ridefinder.common.ApiException;
import com.ridefinder.common.AppProperties;
import com.ridefinder.common.Hashing;
import com.ridefinder.common.Place;
import com.ridefinder.notifications.NotificationService;
import com.ridefinder.requests.ParticipantRepository;
import com.ridefinder.requests.RideRequestRepository;
import com.ridefinder.rides.Ride;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.rides.RideStatus;
import com.ridefinder.rides.RideViews;
import com.ridefinder.users.EmergencyContactRepository;
import com.ridefinder.users.Role;
import com.ridefinder.users.User;
import com.ridefinder.users.UserMapper;
import com.ridefinder.users.UserRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class SafetyService {
    private static final int MAX_REPORTS_PER_DAY = 10;

    private final ReportRepository reports;
    private final BlockedUserRepository blocks;
    private final TripShareRepository shares;
    private final RideRepository rides;
    private final ParticipantRepository participants;
    private final RideRequestRepository requests;
    private final UserRepository users;
    private final EmergencyContactRepository contacts;
    private final NotificationService notifications;
    private final RideViews views;
    private final UserMapper userMapper;
    private final AppProperties props;
    private final Clock clock;

    public SafetyService(ReportRepository reports, BlockedUserRepository blocks, TripShareRepository shares,
                         RideRepository rides, ParticipantRepository participants, RideRequestRepository requests,
                         UserRepository users, EmergencyContactRepository contacts, NotificationService notifications,
                         RideViews views, UserMapper userMapper, AppProperties props, Clock clock) {
        this.reports = reports;
        this.blocks = blocks;
        this.shares = shares;
        this.rides = rides;
        this.participants = participants;
        this.requests = requests;
        this.users = users;
        this.contacts = contacts;
        this.notifications = notifications;
        this.views = views;
        this.userMapper = userMapper;
        this.props = props;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ reports

    public record CreateReportRequest(@NotNull UUID reportedUserId, UUID rideId, @NotNull Report.Category category,
                                      @NotBlank @Size(min = 10, max = 2000) String description) {}

    public record ReportDto(UUID id, UUID reporterId, String reporterName, UUID reportedUserId, String reportedUserName,
                            UUID rideId, Report.Category category, String description, Report.Status status,
                            String resolutionNote, Instant createdAt, Instant resolvedAt) {}

    @Transactional
    public ReportDto report(UUID reporterId, CreateReportRequest req) {
        if (reporterId.equals(req.reportedUserId())) throw ApiException.badRequest("SELF_REPORT", "You can't report yourself.");
        User reported = users.findById(req.reportedUserId()).orElseThrow(() -> ApiException.notFound("User"));
        if (reports.countRecent(reporterId, clock.instant().minus(Duration.ofDays(1))) >= MAX_REPORTS_PER_DAY) {
            throw ApiException.conflict("TOO_MANY_REPORTS", "You've filed many reports today. Our team will review them shortly.");
        }
        if (req.rideId() != null) {
            Ride ride = rides.findById(req.rideId()).orElseThrow(() -> ApiException.notFound("Ride"));
            boolean involved = ride.isHost(reporterId) || participants.isMember(ride.getId(), reporterId)
                    || requests.findLatest(ride.getId(), reporterId).isPresent();
            if (!involved) throw ApiException.forbidden("You can only attach rides you were part of.");
        }
        Report r = new Report();
        r.setReporter(users.getReferenceById(reporterId));
        r.setReportedUser(reported);
        r.setRideId(req.rideId());
        r.setCategory(req.category());
        r.setDescription(req.description().trim());
        reports.saveAndFlush(r);
        users.findByRole(Role.ADMIN).forEach(admin ->
                notifications.notify(admin.getId(), "REPORT_FILED", "New safety report",
                        "A " + req.category().name().toLowerCase().replace('_', ' ') + " report needs review.",
                        "/admin/reports", null, "REPORT:" + r.getId(), NotificationService.Channel.IN_APP));
        return toDto(users.getReferenceById(reporterId), r);
    }

    @Transactional(readOnly = true)
    public List<ReportDto> myReports(UUID reporterId) {
        User me = users.getReferenceById(reporterId);
        return reports.byReporter(reporterId).stream().map(r -> toDto(me, r)).toList();
    }

    public ReportDto toDto(User reporter, Report r) {
        return new ReportDto(r.getId(), reporter.getId(), reporter.getFullName(), r.getReportedUser().getId(),
                r.getReportedUser().getFullName(), r.getRideId(), r.getCategory(), r.getDescription(), r.getStatus(),
                r.getResolutionNote(), r.getCreatedAt(), r.getResolvedAt());
    }

    // ------------------------------------------------------------------ blocking

    public record BlockedDto(UUID userId, String fullName, String avatarUrl, Instant blockedAt) {}

    @Transactional
    public void block(UUID blockerId, UUID blockedId) {
        if (blockerId.equals(blockedId)) throw ApiException.badRequest("SELF_BLOCK", "You can't block yourself.");
        users.findById(blockedId).orElseThrow(() -> ApiException.notFound("User"));
        if (!blocks.existsById(new BlockedUser.Key(blockerId, blockedId))) {
            blocks.save(new BlockedUser(blockerId, blockedId));
        }
    }

    @Transactional
    public void unblock(UUID blockerId, UUID blockedId) {
        blocks.deleteById(new BlockedUser.Key(blockerId, blockedId));
    }

    @Transactional(readOnly = true)
    public List<BlockedDto> blocked(UUID blockerId) {
        return blocks.findByBlockerIdOrderByCreatedAtDesc(blockerId).stream().map(b -> {
            User u = users.findById(b.getBlockedId()).orElse(null);
            return u == null ? null : new BlockedDto(u.getId(), u.getFullName(), userMapper.avatarUrl(u.getAvatarPath()), b.getCreatedAt());
        }).filter(java.util.Objects::nonNull).toList();
    }

    // ------------------------------------------------------------------ trip sharing

    public record CreateShareRequest(@Min(1) @Max(48) Integer hours, boolean includeParticipants, boolean includeEmergencyContacts) {}

    /** The raw token appears only in this response; the database stores its SHA-256 hash. */
    public record ShareCreatedDto(UUID id, String url, String token, Instant expiresAt) {}

    public record ShareDto(UUID id, Instant expiresAt, Instant revokedAt, int viewCount, boolean active,
                           boolean includeParticipants, boolean includeEmergencyContacts, Instant createdAt) {}

    public record PublicTripDto(String status, Place origin, Place destination, Instant departureTime,
                                Instant startedAt, Instant completedAt, List<double[]> route, String vehicleType,
                                String hostFirstName, String hostVerification, String sharedBy,
                                List<String> companions, List<EmergencyDto> emergencyContacts, Instant linkExpiresAt,
                                String disclaimer) {}

    public record EmergencyDto(String name, String phone, String relationship) {}

    @Transactional
    public ShareCreatedDto createShare(UUID userId, UUID rideId, CreateShareRequest req) {
        Ride ride = rides.findWithHost(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        if (!ride.isHost(userId) && !participants.isMember(rideId, userId)) {
            throw ApiException.forbidden("Only the host and confirmed riders can share this trip.");
        }
        if (ride.getStatus() == RideStatus.CANCELLED || ride.getStatus() == RideStatus.COMPLETED) {
            throw ApiException.conflict("RIDE_ENDED", "This ride has ended; there's nothing to share.");
        }
        Duration ttl = req.hours() == null ? props.sharing().defaultTtl() : Duration.ofHours(req.hours());
        if (ttl.compareTo(props.sharing().maxTtl()) > 0) ttl = props.sharing().maxTtl();
        String raw = Hashing.newToken();
        TripShare s = new TripShare();
        s.setRideId(rideId);
        s.setUserId(userId);
        s.setTokenHash(Hashing.sha256(raw));
        s.setIncludeParticipants(req.includeParticipants());
        s.setIncludeEmergency(req.includeEmergencyContacts());
        s.setExpiresAt(clock.instant().plus(ttl));
        shares.save(s);
        return new ShareCreatedDto(s.getId(), props.publicUrl() + "/trip/" + raw, raw, s.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public List<ShareDto> myShares(UUID userId, UUID rideId) {
        Instant now = clock.instant();
        return shares.findByUserIdAndRideIdOrderByCreatedAtDesc(userId, rideId).stream().map(s -> new ShareDto(s.getId(),
                s.getExpiresAt(), s.getRevokedAt(), s.getViewCount(), s.getRevokedAt() == null && s.getExpiresAt().isAfter(now),
                s.isIncludeParticipants(), s.isIncludeEmergency(), s.getCreatedAt())).toList();
    }

    @Transactional
    public void revokeShare(UUID userId, UUID shareId) {
        TripShare s = shares.findById(shareId).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Share link"));
        if (s.getRevokedAt() == null) s.setRevokedAt(clock.instant());
    }

    /** Read-only public view. Unknown, expired and revoked tokens are indistinguishable (404). */
    @Transactional
    public PublicTripDto publicView(String token) {
        if (token == null || token.length() < 20 || token.length() > 100) throw ApiException.notFound("Trip");
        TripShare s = shares.findByTokenHash(Hashing.sha256(token)).orElseThrow(() -> ApiException.notFound("Trip"));
        if (s.getRevokedAt() != null || s.getExpiresAt().isBefore(clock.instant())) throw ApiException.notFound("Trip");
        s.setViewCount(s.getViewCount() + 1);
        Ride ride = rides.findWithHost(s.getRideId()).orElseThrow(() -> ApiException.notFound("Trip"));
        User sharer = users.findById(s.getUserId()).orElseThrow(() -> ApiException.notFound("Trip"));
        var summary = views.summary(ride);
        List<String> companions = s.isIncludeParticipants()
                ? participants.findActiveByRide(ride.getId()).stream().map(p -> firstName(p.getUser().getFullName())).toList()
                : null;
        List<EmergencyDto> emergency = s.isIncludeEmergency()
                ? contacts.findByUserIdOrderByCreatedAt(sharer.getId()).stream()
                .map(c -> new EmergencyDto(c.getName(), c.getPhone(), c.getRelationship())).toList()
                : null;
        return new PublicTripDto(ride.getStatus().name(), summary.origin(), summary.destination(), ride.getDepartureTime(),
                ride.getStartedAt(), ride.getCompletedAt(), views.route(ride), ride.getVehicleType().name(),
                firstName(ride.getHost().getFullName()), ride.getHost().getVerificationLevel().name(),
                firstName(sharer.getFullName()), companions, emergency, s.getExpiresAt(),
                "Shows the planned route and ride status only. Ride Finder does not track live GPS location.");
    }

    private static String firstName(String full) {
        if (full == null) return "";
        String[] parts = full.trim().split("\\s+");
        return parts[0];
    }
}
