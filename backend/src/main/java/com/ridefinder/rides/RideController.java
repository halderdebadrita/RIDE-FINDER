package com.ridefinder.rides;

import com.ridefinder.common.PageResponse;
import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rides")
@Tag(name = "Rides")
public class RideController {
    private final RideService rides;

    public RideController(RideService rides) {
        this.rides = rides;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Publish a ride; the road route is computed on the server")
    public RideDtos.RideDetailDto create(@CurrentUser AuthUser user, @Valid @RequestBody RideDtos.CreateRideRequest req) {
        return rides.create(user.id(), req);
    }

    @GetMapping
    @Operation(summary = "Browse upcoming open rides (use POST /matches/search for route-aware matching)")
    public PageResponse<RideDtos.RideSummaryDto> browse(@CurrentUser AuthUser user,
                                                        @RequestParam(required = false) Instant from,
                                                        @RequestParam(required = false) Instant to,
                                                        @RequestParam(required = false) VehicleType vehicle,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return rides.browse(user.id(), from, to, vehicle, page, size);
    }

    @GetMapping("/mine")
    public RideDtos.MyRidesDto mine(@CurrentUser AuthUser user) {
        return rides.myRides(user.id());
    }

    @GetMapping("/{id}")
    public RideDtos.RideDetailDto get(@CurrentUser AuthUser user, @PathVariable UUID id) {
        return rides.detail(id, user.id());
    }

    @PatchMapping("/{id}")
    public RideDtos.RideDetailDto update(@CurrentUser AuthUser user, @PathVariable UUID id,
                                         @Valid @RequestBody RideDtos.UpdateRideRequest req) {
        return rides.update(id, user.id(), req);
    }

    @PostMapping("/{id}/cancel")
    public RideDtos.RideDetailDto cancel(@CurrentUser AuthUser user, @PathVariable UUID id,
                                         @Valid @RequestBody(required = false) RideDtos.CancelRequest req) {
        return rides.cancel(id, user.id(), req == null ? null : req.reason(), false);
    }

    @PostMapping("/{id}/start")
    public RideDtos.RideDetailDto start(@CurrentUser AuthUser user, @PathVariable UUID id) {
        return rides.start(id, user.id());
    }

    @PostMapping("/{id}/complete")
    public RideDtos.RideDetailDto complete(@CurrentUser AuthUser user, @PathVariable UUID id) {
        return rides.complete(id, user.id());
    }
}
