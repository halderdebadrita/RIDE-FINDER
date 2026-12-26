package com.ridefinder.matching;

import com.ridefinder.common.LatLng;
import com.ridefinder.common.Place;
import com.ridefinder.rides.RideDtos;
import com.ridefinder.rides.VehicleType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class MatchDtos {
    private MatchDtos() {}

    public enum SortBy { BEST_MATCH, DEPARTURE, CHEAPEST, LEAST_DETOUR }

    public record SearchRequest(
            @NotNull @Valid Place origin,
            @NotNull @Valid Place destination,
            @NotNull Instant departureTime,
            @Min(0) @Max(240) Integer flexibilityMinutes,
            VehicleType vehiclePreference,
            Boolean womenOnly,
            @Min(0) @Max(100) Integer minScore,
            SortBy sortBy) {}

    /**
     * One ranked match. Distances marked {@code estimate=true} come from the offline fallback rather than the road
     * network; {@code detourSource} says how the doorstep detour was computed.
     */
    public record MatchDto(
            RideDtos.RideSummaryDto ride,
            int score,
            String compatibility,
            double sharedDistanceKm,
            int coveragePercent,
            double pickupGapKm,
            double dropoffGapKm,
            LatLng meetPoint,
            LatLng leavePoint,
            double detourKm,
            int extraMinutes,
            String detourSource,
            long departureDiffMinutes,
            String timing,
            int estimatedContribution,
            List<String> reasons,
            Map<String, Double> components,
            List<double[]> route) {}

    public record SearchResponse(List<MatchDto> matches, double yourRouteKm, int yourRouteMinutes, String routeSource,
                                 List<double[]> yourRoute, int candidatesConsidered, List<String> notes) {}
}
