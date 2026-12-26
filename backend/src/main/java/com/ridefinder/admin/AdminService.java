package com.ridefinder.admin;

import com.ridefinder.auth.RefreshTokenRepository;
import com.ridefinder.common.ApiException;
import com.ridefinder.common.PageResponse;
import com.ridefinder.requests.ParticipantRepository;
import com.ridefinder.requests.RequestStatus;
import com.ridefinder.requests.RideRequestRepository;
import com.ridefinder.reviews.ReviewService;
import com.ridefinder.rides.RideDtos;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.rides.RideService;
import com.ridefinder.rides.RideStatus;
import com.ridefinder.rides.RideViews;
import com.ridefinder.safety.Report;
import com.ridefinder.safety.ReportRepository;
import com.ridefinder.safety.SafetyService;
import com.ridefinder.users.Role;
import com.ridefinder.users.User;
import com.ridefinder.users.UserRepository;
import com.ridefinder.users.UserStatus;
import com.ridefinder.users.VerificationLevel;
import jakarta.persistence.EntityManager;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Moderation and platform statistics. Every state-changing action writes an audit log entry. */
@Service
public class AdminService {
    private final UserRepository users;
    private final RideRepository rides;
    private final RideRequestRepository requests;
    private final ParticipantRepository participants;
    private final ReportRepository reports;
    private final RefreshTokenRepository refreshTokens;
    private final AdminAuditLogRepository audit;
    private final RideService rideService;
    private final ReviewService reviewService;
    private final SafetyService safetyService;
    private final RideViews views;
    private final EntityManager em;
    private final Clock clock;

    public AdminService(UserRepository users, RideRepository rides, RideRequestRepository requests,
                        ParticipantRepository participants, ReportRepository reports, RefreshTokenRepository refreshTokens,
                        AdminAuditLogRepository audit, RideService rideService, ReviewService reviewService,
                        SafetyService safetyService, RideViews views, EntityManager em, Clock clock) {
        this.users = users;
        this.rides = rides;
        this.requests = requests;
        this.participants = participants;
        this.reports = reports;
        this.refreshTokens = refreshTokens;
        this.audit = audit;
        this.rideService = rideService;
        this.reviewService = reviewService;
        this.safetyService = safetyService;
        this.views = views;
        this.em = em;
        this.clock = clock;
    }

    public record PopularRouteDto(String origin, String destination, long rides) {}

    public record DashboardDto(long registeredStudents, long verifiedStudents, long activeRides, long completedRides,
                               long cancelledRides, long pendingJoinRequests, double averageParticipantsPerRide,
                               long estimatedSavingsRupees, double cancellationRate, long openReports,
                               long suspendedUsers, List<PopularRouteDto> popularRoutes) {}

    public record AdminUserDto(UUID id, String email, String fullName, String department, Short yearOfStudy, Role role,
                               UserStatus status, boolean emailVerified, VerificationLevel verificationLevel,
                               Instant suspendedUntil, Double rating, int ridesCompleted, int ridesCancelled,
                               Instant createdAt) {}

    public record SuspendRequest(@NotNull @Min(1) @Max(365) Integer days, @Size(max = 500) String reason) {}

    public record ReasonRequest(@Size(max = 500) String reason) {}

    public record ReportUpdateRequest(@NotNull Report.Status status, @Size(max = 1000) String resolutionNote) {}

    public record AuditDto(UUID id, UUID adminId, String adminName, String action, String targetType, UUID targetId,
                           String details, Instant createdAt) {}

    @Transactional(readOnly = true)
    public DashboardDto dashboard() {
        long completed = rides.countByStatus(RideStatus.COMPLETED);
        long cancelled = rides.countByStatus(RideStatus.CANCELLED);
        Number avg = (Number) em.createNativeQuery("""
                select coalesce(avg(cnt), 0) from (
                  select r.id, count(p.id) as cnt from rides r
                  left join ride_participants p on p.ride_id = r.id and p.status = 'COMPLETED'
                  where r.status = 'COMPLETED' group by r.id) t
                """).getSingleResult();
        // Rough savings: with n riders sharing a fare F, the group avoids paying roughly F * n / (n + 1) extra.
        Number savings = (Number) em.createNativeQuery("""
                select coalesce(sum(r.estimated_fare * t.cnt::numeric / (t.cnt + 1)), 0) from rides r join (
                  select ride_id, count(*) as cnt from ride_participants where status = 'COMPLETED' group by ride_id) t
                on t.ride_id = r.id where r.status = 'COMPLETED'
                """).getSingleResult();
        long suspended = users.search(null, UserStatus.SUSPENDED, PageRequest.of(0, 1)).getTotalElements();
        return new DashboardDto(users.count(), users.countByEmailVerifiedTrue(), rides.countActive(), completed, cancelled,
                requests.countByStatus(RequestStatus.PENDING), Math.round(avg.doubleValue() * 10) / 10.0,
                Math.round(savings.doubleValue()), completed + cancelled == 0 ? 0
                : Math.round(1000.0 * cancelled / (completed + cancelled)) / 1000.0,
                reports.countByStatus(Report.Status.OPEN) + reports.countByStatus(Report.Status.IN_REVIEW), suspended,
                rides.popularRoutes().stream().map(p -> new PopularRouteDto(p.getOriginName(), p.getDestinationName(), p.getRides())).toList());
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserDto> users(String q, UserStatus status, int page, int size) {
        String query = q == null || q.isBlank() ? null : q.trim();
        return PageResponse.of(users.search(query, status, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))), this::toDto);
    }

    @Transactional
    public AdminUserDto suspend(UUID adminId, UUID userId, SuspendRequest req) {
        User u = target(adminId, userId);
        u.setStatus(UserStatus.SUSPENDED);
        u.setSuspendedUntil(clock.instant().plus(Duration.ofDays(req.days())));
        kickOut(u);
        log(adminId, "USER_SUSPENDED", "USER", userId, req.days() + " days" + (req.reason() == null ? "" : ": " + req.reason()));
        return toDto(u);
    }

    @Transactional
    public AdminUserDto ban(UUID adminId, UUID userId, ReasonRequest req) {
        User u = target(adminId, userId);
        u.setStatus(UserStatus.BANNED);
        u.setSuspendedUntil(null);
        kickOut(u);
        log(adminId, "USER_BANNED", "USER", userId, req == null ? null : req.reason());
        return toDto(u);
    }

    @Transactional
    public AdminUserDto reinstate(UUID adminId, UUID userId) {
        User u = target(adminId, userId);
        u.setStatus(UserStatus.ACTIVE);
        u.setSuspendedUntil(null);
        log(adminId, "USER_REINSTATED", "USER", userId, null);
        return toDto(u);
    }

    @Transactional
    public AdminUserDto verifyStudent(UUID adminId, UUID userId, boolean verified) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (verified) {
            if (!u.isEmailVerified()) throw ApiException.conflict("EMAIL_UNVERIFIED", "The student must verify their email first.");
            u.setVerificationLevel(VerificationLevel.INSTITUTION_VERIFIED);
        } else {
            u.setVerificationLevel(u.isEmailVerified() ? VerificationLevel.EMAIL_VERIFIED : VerificationLevel.UNVERIFIED);
        }
        log(adminId, verified ? "STUDENT_VERIFIED" : "STUDENT_VERIFICATION_REVOKED", "USER", userId, null);
        return toDto(u);
    }

    @Transactional(readOnly = true)
    public PageResponse<RideDtos.RideSummaryDto> rides(RideStatus status, int page, int size) {
        return PageResponse.of(rides.adminList(status, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))), views::summary);
    }

    @Transactional
    public RideDtos.RideDetailDto cancelRide(UUID adminId, UUID rideId, ReasonRequest req) {
        RideDtos.RideDetailDto d = rideService.cancel(rideId, adminId, req == null ? null : req.reason(), true);
        log(adminId, "RIDE_CANCELLED", "RIDE", rideId, req == null ? null : req.reason());
        return d;
    }

    @Transactional(readOnly = true)
    public PageResponse<SafetyService.ReportDto> reports(Report.Status status, int page, int size) {
        return PageResponse.of(reports.adminList(status, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))),
                r -> safetyService.toDto(r.getReporter(), r));
    }

    @Transactional
    public SafetyService.ReportDto updateReport(UUID adminId, UUID reportId, ReportUpdateRequest req) {
        Report r = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        r.setStatus(req.status());
        r.setResolutionNote(req.resolutionNote());
        r.setHandledBy(adminId);
        r.setResolvedAt(req.status() == Report.Status.RESOLVED || req.status() == Report.Status.DISMISSED ? clock.instant() : null);
        log(adminId, "REPORT_" + req.status().name(), "REPORT", reportId, req.resolutionNote());
        return safetyService.toDto(r.getReporter(), r);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewService.ReviewDto> reviews(int page, int size) {
        return reviewService.adminList(page, size);
    }

    @Transactional
    public ReviewService.ReviewDto hideReview(UUID adminId, UUID reviewId, boolean hidden) {
        ReviewService.ReviewDto d = reviewService.setHidden(reviewId, hidden);
        log(adminId, hidden ? "REVIEW_HIDDEN" : "REVIEW_RESTORED", "REVIEW", reviewId, null);
        return d;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditDto> auditLog(int page, int size) {
        return PageResponse.of(audit.findAllByOrderByCreatedAtDesc(PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))),
                a -> new AuditDto(a.getId(), a.getAdminId(), users.findById(a.getAdminId()).map(User::getFullName).orElse("?"),
                        a.getAction(), a.getTargetType(), a.getTargetId(), a.getDetails(), a.getCreatedAt()));
    }

    private User target(UUID adminId, UUID userId) {
        if (adminId.equals(userId)) throw ApiException.badRequest("SELF_ACTION", "You can't moderate your own account.");
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (u.getRole() == Role.ADMIN) throw ApiException.forbidden("Administrators can't be moderated here.");
        return u;
    }

    private void kickOut(User u) {
        u.setTokenVersion(u.getTokenVersion() + 1);
        refreshTokens.revokeAllForUser(u.getId(), clock.instant());
    }

    private void log(UUID adminId, String action, String targetType, UUID targetId, String details) {
        AdminAuditLog a = new AdminAuditLog();
        a.setAdminId(adminId);
        a.setAction(action);
        a.setTargetType(targetType);
        a.setTargetId(targetId);
        a.setDetails(details == null ? null : details.substring(0, Math.min(1000, details.length())));
        audit.save(a);
    }

    private AdminUserDto toDto(User u) {
        return new AdminUserDto(u.getId(), u.getEmail(), u.getFullName(), u.getDepartment(), u.getYearOfStudy(), u.getRole(),
                u.getStatus(), u.isEmailVerified(), u.getVerificationLevel(), u.getSuspendedUntil(), u.averageRating(),
                u.getRidesCompleted(), u.getRidesCancelled(), u.getCreatedAt());
    }

    long participantsTotal() {
        return participants.countActive();
    }
}
