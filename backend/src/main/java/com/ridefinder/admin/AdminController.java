package com.ridefinder.admin;

import com.ridefinder.common.PageResponse;
import com.ridefinder.reviews.ReviewService;
import com.ridefinder.rides.RideDtos;
import com.ridefinder.rides.RideStatus;
import com.ridefinder.safety.Report;
import com.ridefinder.safety.SafetyService;
import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import com.ridefinder.users.UserStatus;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Admin API. Protected twice: by URL in SecurityConfig and by method security here. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin")
public class AdminController {
    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/dashboard")
    public AdminService.DashboardDto dashboard() {
        return admin.dashboard();
    }

    @GetMapping("/users")
    public PageResponse<AdminService.AdminUserDto> users(@RequestParam(required = false) String q,
                                                         @RequestParam(required = false) UserStatus status,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return admin.users(q, status, page, size);
    }

    @PostMapping("/users/{id}/suspend")
    public AdminService.AdminUserDto suspend(@CurrentUser AuthUser me, @PathVariable UUID id,
                                             @Valid @RequestBody AdminService.SuspendRequest req) {
        return admin.suspend(me.id(), id, req);
    }

    @PostMapping("/users/{id}/ban")
    public AdminService.AdminUserDto ban(@CurrentUser AuthUser me, @PathVariable UUID id,
                                         @Valid @RequestBody(required = false) AdminService.ReasonRequest req) {
        return admin.ban(me.id(), id, req);
    }

    @PostMapping("/users/{id}/reinstate")
    public AdminService.AdminUserDto reinstate(@CurrentUser AuthUser me, @PathVariable UUID id) {
        return admin.reinstate(me.id(), id);
    }

    @PostMapping("/users/{id}/verify")
    public AdminService.AdminUserDto verify(@CurrentUser AuthUser me, @PathVariable UUID id,
                                            @RequestParam(defaultValue = "true") boolean verified) {
        return admin.verifyStudent(me.id(), id, verified);
    }

    @GetMapping("/rides")
    public PageResponse<RideDtos.RideSummaryDto> rides(@RequestParam(required = false) RideStatus status,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return admin.rides(status, page, size);
    }

    @PostMapping("/rides/{id}/cancel")
    public RideDtos.RideDetailDto cancelRide(@CurrentUser AuthUser me, @PathVariable UUID id,
                                             @Valid @RequestBody(required = false) AdminService.ReasonRequest req) {
        return admin.cancelRide(me.id(), id, req);
    }

    @GetMapping("/reports")
    public PageResponse<SafetyService.ReportDto> reports(@RequestParam(required = false) Report.Status status,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return admin.reports(status, page, size);
    }

    @PatchMapping("/reports/{id}")
    public SafetyService.ReportDto updateReport(@CurrentUser AuthUser me, @PathVariable UUID id,
                                                @Valid @RequestBody AdminService.ReportUpdateRequest req) {
        return admin.updateReport(me.id(), id, req);
    }

    @GetMapping("/reviews")
    public PageResponse<ReviewService.ReviewDto> reviews(@RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return admin.reviews(page, size);
    }

    @PostMapping("/reviews/{id}/hide")
    public ReviewService.ReviewDto hide(@CurrentUser AuthUser me, @PathVariable UUID id,
                                        @RequestParam(defaultValue = "true") boolean hidden) {
        return admin.hideReview(me.id(), id, hidden);
    }

    @GetMapping("/audit-logs")
    public PageResponse<AdminService.AuditDto> audit(@RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "30") int size) {
        return admin.auditLog(page, size);
    }
}
