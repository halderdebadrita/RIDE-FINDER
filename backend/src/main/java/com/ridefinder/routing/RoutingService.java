package com.ridefinder.routing;

import com.ridefinder.common.GeoUtils;
import com.ridefinder.common.LatLng;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Front door for routing: caches results, falls back to {@link EstimateRoutingProvider} when the primary provider
 * fails, and backs off from a failing provider for a minute so requests are not slowed by repeated timeouts.
 */
public class RoutingService {
    private static final Logger log = LoggerFactory.getLogger(RoutingService.class);
    private static final int MAX_STORED_POINTS = 500;
    private static final long BACKOFF_MS = 60_000;
    private static final int CACHE_SIZE = 2_000;

    private final RoutingProvider primary;
    private final RoutingProvider fallback;
    private final Clock clock;
    private volatile long primaryDisabledUntil = 0;
    private final Map<String, RouteResult> cache = java.util.Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, RouteResult> eldest) {
                    return size() > CACHE_SIZE;
                }
            });

    public RoutingService(RoutingProvider primary, RoutingProvider fallback, Clock clock) {
        this.primary = primary;
        this.fallback = fallback;
        this.clock = clock;
    }

    public RouteResult route(List<LatLng> waypoints) {
        String key = waypoints.stream().map(p -> String.format(Locale.ROOT, "%.5f,%.5f", p.lat(), p.lng()))
                .collect(Collectors.joining(";"));
        RouteResult cached = cache.get(key);
        if (cached != null) return cached;
        RouteResult result = null;
        if (primary != null && clock.millis() >= primaryDisabledUntil) {
            try {
                result = primary.route(waypoints);
            } catch (RoutingException e) {
                primaryDisabledUntil = clock.millis() + BACKOFF_MS;
                log.warn("Routing provider {} failed ({}); using estimate fallback for {}s", primary.name(),
                        e.getMessage(), BACKOFF_MS / 1000);
            }
        }
        if (result == null) result = fallback.route(waypoints);
        result = new RouteResult(GeoUtils.downsample(result.geometry(), MAX_STORED_POINTS), result.distanceM(),
                result.durationS(), result.source());
        cache.put(key, result);
        return result;
    }

    public RouteResult route(LatLng from, LatLng to) {
        return route(List.of(from, to));
    }
}
