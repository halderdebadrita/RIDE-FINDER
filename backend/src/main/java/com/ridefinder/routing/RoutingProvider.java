package com.ridefinder.routing;

import com.ridefinder.common.LatLng;

import java.util.List;

/**
 * Pluggable road-routing backend (OSRM today; OpenRouteService or a self-hosted engine can be added by implementing
 * this interface). The matching engine depends only on this abstraction.
 */
public interface RoutingProvider {
    String name();

    /** Route visiting the waypoints in order. Throws {@link RoutingException} when the provider cannot answer. */
    RouteResult route(List<LatLng> waypoints);
}
