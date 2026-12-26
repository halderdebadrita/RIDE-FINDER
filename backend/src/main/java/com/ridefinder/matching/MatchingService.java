package com.ridefinder.matching;

import com.ridefinder.common.AppProperties;
import com.ridefinder.common.ApiException;
import com.ridefinder.common.GeoUtils;
import com.ridefinder.common.LatLng;
import com.ridefinder.fares.FareService;
import com.ridefinder.requests.ParticipantRepository;
import com.ridefinder.rides.Ride;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.rides.RideService;
import com.ridefinder.rides.RideViews;
import com.ridefinder.routing.RouteResult;
import com.ridefinder.routing.RoutingService;
import com.ridefinder.users.User;
import com.ridefinder.users.UserRepository;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.linearref.LengthIndexedLine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Route-aware ride matching.
 *
 * <ol>
 *   <li>Rider's own road route is computed (for coverage and the map).</li>
 *   <li>PostGIS pre-filter: open rides in the time window whose stored road route passes within the pickup and
 *       drop-off gap limits, with status, seats, women-only and blocks applied in SQL.</li>
 *   <li>Each candidate is scored by {@link MatchScorer}: direction along the route (opposite journeys are rejected),
 *       shared distance and coverage, pickup/drop-off gaps, timing vs. both flexibility windows, host reliability,
 *       rating and preferences.</li>
 *   <li>For the best candidates the doorstep detour is computed with the routing provider (host origin, rider
 *       pickup, rider drop-off, host destination) and the score is refined.</li>
 * </ol>
 * Straight-line distance is used only inside the pre-filter, never as the final decision.
 */
@Service
public class MatchingService {
    private final RideRepository rides;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final RoutingService routing;
    private final FareService fares;
    private final RideViews views;
    private final MatchScorer scorer;
    private final AppProperties.Matching cfg;

    public MatchingService(RideRepository rides, ParticipantRepository participants, UserRepository users,
                           RoutingService routing, FareService fares, RideViews views, AppProperties props) {
        this.rides = rides;
        this.participants = participants;
        this.users = users;
        this.routing = routing;
        this.fares = fares;
        this.views = views;
        this.cfg = props.matching();
        this.scorer = new MatchScorer(cfg);
    }

    @Transactional(readOnly = true)
    public MatchDtos.SearchResponse search(UUID riderId, MatchDtos.SearchRequest req) {
        User rider = users.findById(riderId).orElseThrow(() -> ApiException.notFound("User"));
        boolean womenEligible = RideService.womenEligible(rider);
        int flex = req.flexibilityMinutes() == null ? 30 : req.flexibilityMinutes();
        LatLng origin = req.origin().location();
        LatLng dest = req.destination().location();
        if (GeoUtils.haversineM(origin, dest) < 500) {
            throw ApiException.badRequest("ROUTE_TOO_SHORT", "Start and destination are too close together.");
        }
        RouteResult riderRoute = routing.route(origin, dest);
        List<String> notes = new ArrayList<>();
        if (riderRoute.source() == RouteResult.RouteSource.ESTIMATE) {
            notes.add("Road routing is unavailable right now; distances are estimates.");
        }

        Instant preferred = req.departureTime();
        int window = Math.min(cfg.searchWindowMinutes(), flex + 180);
        double pickupDeg = degrees(cfg.maxPickupGapM());
        double dropDeg = degrees(cfg.maxDropoffGapM());
        List<RideRepository.MatchRow> rows = rides.findMatchCandidates(origin.lat(), origin.lng(), dest.lat(), dest.lng(), 1,
                preferred.minus(Duration.ofMinutes(window)), preferred.plus(Duration.ofMinutes(window)), preferred,
                riderId, womenEligible, pickupDeg, dropDeg, cfg.maxPickupGapM(), cfg.maxDropoffGapM(), cfg.candidateLimit());

        Map<UUID, Ride> byId = rides.findAllWithHost(rows.stream().map(RideRepository.MatchRow::getId).toList()).stream()
                .collect(Collectors.toMap(Ride::getId, Function.identity()));

        List<Scored> scored = new ArrayList<>();
        for (RideRepository.MatchRow row : rows) {
            Ride ride = byId.get(row.getId());
            if (ride == null) continue;
            if (Boolean.TRUE.equals(req.womenOnly()) && !ride.isWomenOnly()) continue;
            // Defence in depth: the SQL already applies these rules.
            if (MatchEligibility.check(new MatchEligibility.Context(ride.getStatus(), ride.getSeatsAvailable(), 1,
                    ride.isWomenOnly(), womenEligible, ride.isHost(riderId), false, false)).isPresent()) continue;
            MatchScorer.Input input = input(ride, row, riderRoute.distanceM(), null, preferred, flex, req);
            MatchScorer.Evaluation eval = scorer.evaluate(input);
            if (eval.compatible()) scored.add(new Scored(ride, row, eval, null, null, "NOT_COMPUTED"));
        }

        // Refine the strongest candidates with a real doorstep-detour calculation.
        scored.sort(Comparator.comparingInt((Scored s) -> -s.eval.score()));
        List<Scored> refined = new ArrayList<>();
        for (int i = 0; i < scored.size(); i++) {
            Scored s = scored.get(i);
            if (i < cfg.routedCandidateLimit()) {
                RouteResult via = routing.route(List.of(GeoUtils.latLng(s.ride.getOriginPoint()), origin, dest,
                        GeoUtils.latLng(s.ride.getDestinationPoint())));
                double detour = Math.max(0, via.distanceM() - s.ride.getRouteDistanceM());
                double extra = Math.max(0, via.durationS() - s.ride.getRouteDurationS());
                MatchScorer.Evaluation eval = scorer.evaluate(input(s.ride, s.row, riderRoute.distanceM(), detour, preferred, flex, req));
                refined.add(new Scored(s.ride, s.row, eval, detour, extra,
                        via.source() == RouteResult.RouteSource.ROAD_NETWORK ? "ROAD_NETWORK" : "ESTIMATE"));
            } else {
                refined.add(s);
            }
        }

        int minScore = req.minScore() == null ? 0 : req.minScore();
        List<MatchDtos.MatchDto> matches = refined.stream()
                .filter(s -> s.eval.compatible() && s.eval.score() >= minScore)
                .map(s -> toDto(s, riderId, preferred))
                .sorted(comparator(req.sortBy()))
                .toList();

        return new MatchDtos.SearchResponse(matches, round1(riderRoute.distanceM() / 1000),
                (int) Math.round(riderRoute.durationS() / 60), riderRoute.source().name(),
                GeoUtils.downsample(riderRoute.geometry(), 300).stream().map(p -> new double[]{p.lat(), p.lng()}).toList(),
                rows.size(), notes);
    }

    private MatchScorer.Input input(Ride ride, RideRepository.MatchRow row, double riderDistance, Double detour,
                                    Instant preferred, int flex, MatchDtos.SearchRequest req) {
        long diff = Duration.between(preferred, ride.getDepartureTime()).toMinutes();
        Boolean vehicleMatch = req.vehiclePreference() == null ? null : req.vehiclePreference() == ride.getVehicleType();
        return new MatchScorer.Input(ride.getRouteDistanceM(), row.getPickupFraction(), row.getDropoffFraction(),
                row.getPickupGapM(), row.getDropoffGapM(), riderDistance, detour, diff, flex, ride.getFlexibilityMinutes(),
                ride.getHost().reliability(), ride.getHost().averageRating(), vehicleMatch);
    }

    private MatchDtos.MatchDto toDto(Scored s, UUID riderId, Instant preferred) {
        Ride ride = s.ride;
        LengthIndexedLine line = new LengthIndexedLine(ride.getRoute());
        double len = ride.getRoute().getLength();
        Coordinate meet = line.extractPoint(s.row.getPickupFraction() * len);
        Coordinate leave = line.extractPoint(s.row.getDropoffFraction() * len);
        long diff = Duration.between(preferred, ride.getDepartureTime()).toMinutes();
        int contribution = fares.quote(ride, participants.findActiveByRide(ride.getId()), riderId,
                s.row.getPickupFraction(), s.row.getDropoffFraction());
        int score = s.eval.score();
        String compatibility = score >= 80 ? "EXCELLENT" : score >= 65 ? "GOOD" : score >= 50 ? "FAIR" : "WEAK";
        String timing = Math.abs(diff) <= 10 ? "ON_TIME" : Math.abs(diff) <= 30 ? "CLOSE" : "FLEXIBLE";
        List<String> reasons = new ArrayList<>(s.eval.reasons());
        if (s.detourM != null) {
            reasons.add(s.detourM < 500 ? "No real detour needed for the host."
                    : String.format(java.util.Locale.ROOT, "Door-to-door would add about %.1f km for the host (%s).",
                    s.detourM / 1000, s.detourSource.equals("ROAD_NETWORK") ? "road route" : "estimate"));
        }
        return new MatchDtos.MatchDto(views.summary(ride), score, compatibility,
                round1(s.eval.sharedDistanceM() / 1000), (int) Math.round(s.eval.coverage() * 100),
                round1(s.row.getPickupGapM() / 1000), round1(s.row.getDropoffGapM() / 1000),
                new LatLng(meet.y, meet.x), new LatLng(leave.y, leave.x),
                s.detourM == null ? -1 : round1(s.detourM / 1000),
                s.extraS == null ? -1 : (int) Math.round(s.extraS / 60), s.detourSource, diff, timing, contribution,
                reasons, s.eval.components(), views.route(ride));
    }

    private static Comparator<MatchDtos.MatchDto> comparator(MatchDtos.SortBy sort) {
        if (sort == null) sort = MatchDtos.SortBy.BEST_MATCH;
        return switch (sort) {
            case DEPARTURE -> Comparator.comparing(m -> m.ride().departureTime());
            case CHEAPEST -> Comparator.comparingInt(MatchDtos.MatchDto::estimatedContribution);
            case LEAST_DETOUR -> Comparator.comparingDouble(m -> m.detourKm() < 0 ? Double.MAX_VALUE : m.detourKm());
            case BEST_MATCH -> Comparator.comparingInt((MatchDtos.MatchDto m) -> -m.score());
        };
    }

    /** Conservative metres-to-degrees conversion for the index-backed pre-filter (longitude degrees are shorter). */
    private static double degrees(double metres) {
        return metres / 111_320.0 / Math.cos(Math.toRadians(30));
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private record Scored(Ride ride, RideRepository.MatchRow row, MatchScorer.Evaluation eval, Double detourM,
                          Double extraS, String detourSource) {}
}
