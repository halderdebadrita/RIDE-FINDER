package com.ridefinder.routing;

import com.ridefinder.common.GeoUtils;
import com.ridefinder.common.LatLng;

import java.util.ArrayList;
import java.util.List;

/**
 * Offline fallback used when no road-routing service is reachable. Geometry is the straight path between waypoints,
 * densified so that along-route projections still work; distance is the great-circle distance multiplied by a
 * circuity factor (roads are rarely straight) and duration assumes an average city speed. Results are flagged
 * {@link RouteResult.RouteSource#ESTIMATE}.
 */
public class EstimateRoutingProvider implements RoutingProvider {
    private static final double DENSIFY_STEP_M = 400;
    private final double circuity;
    private final double speedKmh;

    public EstimateRoutingProvider(double circuity, double speedKmh) {
        this.circuity = circuity;
        this.speedKmh = speedKmh;
    }

    @Override
    public String name() {
        return "estimate";
    }

    @Override
    public RouteResult route(List<LatLng> waypoints) {
        if (waypoints.size() < 2) throw new RoutingException("At least two waypoints are required");
        List<LatLng> geometry = new ArrayList<>();
        double straight = 0;
        for (int i = 1; i < waypoints.size(); i++) {
            LatLng a = waypoints.get(i - 1);
            LatLng b = waypoints.get(i);
            double d = GeoUtils.haversineM(a, b);
            straight += d;
            int steps = Math.max(1, (int) Math.ceil(d / DENSIFY_STEP_M));
            for (int s = (i == 1 ? 0 : 1); s <= steps; s++) {
                double t = s / (double) steps;
                geometry.add(new LatLng(a.lat() + (b.lat() - a.lat()) * t, a.lng() + (b.lng() - a.lng()) * t));
            }
        }
        if (geometry.size() < 2) geometry.add(waypoints.get(waypoints.size() - 1));
        double distance = Math.max(1, straight * circuity);
        double duration = Math.max(1, distance / (speedKmh * 1000 / 3600));
        return new RouteResult(geometry, distance, duration, RouteResult.RouteSource.ESTIMATE);
    }
}
