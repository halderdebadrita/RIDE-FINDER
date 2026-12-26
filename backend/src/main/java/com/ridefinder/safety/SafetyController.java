package com.ridefinder.safety;

import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Safety")
public class SafetyController {
    private final SafetyService safety;

    public SafetyController(SafetyService safety) {
        this.safety = safety;
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public SafetyService.ReportDto report(@CurrentUser AuthUser user, @Valid @RequestBody SafetyService.CreateReportRequest req) {
        return safety.report(user.id(), req);
    }

    @GetMapping("/reports/mine")
    public List<SafetyService.ReportDto> myReports(@CurrentUser AuthUser user) {
        return safety.myReports(user.id());
    }

    @GetMapping("/blocks")
    public List<SafetyService.BlockedDto> blocked(@CurrentUser AuthUser user) {
        return safety.blocked(user.id());
    }

    @PostMapping("/blocks/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(@CurrentUser AuthUser user, @PathVariable UUID userId) {
        safety.block(user.id(), userId);
    }

    @DeleteMapping("/blocks/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@CurrentUser AuthUser user, @PathVariable UUID userId) {
        safety.unblock(user.id(), userId);
    }

    @PostMapping("/rides/{rideId}/shares")
    @ResponseStatus(HttpStatus.CREATED)
    public SafetyService.ShareCreatedDto share(@CurrentUser AuthUser user, @PathVariable UUID rideId,
                                               @Valid @RequestBody SafetyService.CreateShareRequest req) {
        return safety.createShare(user.id(), rideId, req);
    }

    @GetMapping("/rides/{rideId}/shares")
    public List<SafetyService.ShareDto> shares(@CurrentUser AuthUser user, @PathVariable UUID rideId) {
        return safety.myShares(user.id(), rideId);
    }

    @PostMapping("/shares/{shareId}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@CurrentUser AuthUser user, @PathVariable UUID shareId) {
        safety.revokeShare(user.id(), shareId);
    }

    /** Public, unauthenticated, read-only trip view for a trusted contact. */
    @GetMapping("/public/trips/{token}")
    public ResponseEntity<SafetyService.PublicTripDto> publicTrip(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Robots-Tag", "noindex")
                .body(safety.publicView(token));
    }
}
