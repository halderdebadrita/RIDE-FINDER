package com.ridefinder.routing;

import com.ridefinder.common.LatLng;

import java.util.List;

/**
 * A computed route. {@code source} tells callers whether this came from a real road network (ROAD_NETWORK) or the
 * offline straight-line estimate (ESTIMATE); the UI labels estimates explicitly.
 */
public record RouteResult(List<LatLng> geometry, double distanceM, double durationS, RouteSource source) {
    public enum RouteSource { ROAD_NETWORK, ESTIMATE }
}
