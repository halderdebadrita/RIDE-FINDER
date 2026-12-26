package com.ridefinder.routing;

import com.fasterxml.jackson.databind.JsonNode;
import com.ridefinder.common.LatLng;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** OSRM HTTP API client ({@code /route/v1/driving}). Works with the public demo server or a self-hosted instance. */
public class OsrmRoutingProvider implements RoutingProvider {
    private final RestClient client;

    public OsrmRoutingProvider(RestClient.Builder builder, String baseUrl, Duration timeout) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout((int) timeout.toMillis());
        rf.setReadTimeout((int) timeout.toMillis());
        this.client = builder.baseUrl(baseUrl).requestFactory(rf)
                .defaultHeader("User-Agent", "RideFinder/0.1").build();
    }

    @Override
    public String name() {
        return "osrm";
    }

    @Override
    public RouteResult route(List<LatLng> waypoints) {
        String coords = waypoints.stream()
                .map(p -> String.format(Locale.ROOT, "%.6f,%.6f", p.lng(), p.lat()))
                .collect(Collectors.joining(";"));
        JsonNode body;
        try {
            body = client.get()
                    .uri("/route/v1/driving/" + coords + "?overview=full&geometries=geojson&steps=false")
                    .retrieve().body(JsonNode.class);
        } catch (Exception e) {
            throw new RoutingException("OSRM request failed: " + e.getMessage(), e);
        }
        if (body == null || !"Ok".equals(body.path("code").asText()) || body.path("routes").isEmpty()) {
            throw new RoutingException("OSRM returned no route: " + (body == null ? "empty" : body.path("code").asText()));
        }
        JsonNode r = body.path("routes").get(0);
        List<LatLng> geometry = new ArrayList<>();
        for (JsonNode c : r.path("geometry").path("coordinates")) {
            geometry.add(new LatLng(c.get(1).asDouble(), c.get(0).asDouble()));
        }
        if (geometry.size() < 2) throw new RoutingException("OSRM geometry too short");
        return new RouteResult(geometry, r.path("distance").asDouble(), r.path("duration").asDouble(),
                RouteResult.RouteSource.ROAD_NETWORK);
    }
}
