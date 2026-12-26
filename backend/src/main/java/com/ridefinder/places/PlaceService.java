package com.ridefinder.places;

import com.fasterxml.jackson.databind.JsonNode;
import com.ridefinder.common.AppProperties;
import com.ridefinder.common.LatLng;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Location autocomplete: a curated list of places SRM students travel between (instant, offline) plus an optional
 * OpenStreetMap Nominatim lookup restricted to the Chennai region. Nominatim results are cached and requests are
 * throttled to one per second per its usage policy.
 */
@Service
public class PlaceService {
    private static final Logger log = LoggerFactory.getLogger(PlaceService.class);

    public record PlaceDto(String name, String description, LatLng location, String category, String source) {}

    static final List<PlaceDto> POPULAR = List.of(
            p("SRM IST Main Gate, Kattankulathur", "Campus", 12.8231, 80.0444, "CAMPUS"),
            p("SRM Tech Park", "Campus", 12.8248, 80.0451, "CAMPUS"),
            p("Potheri Railway Station", "Potheri", 12.8216, 80.0377, "STATION"),
            p("Estancia, Potheri", "Residential township", 12.8352, 80.0505, "AREA"),
            p("Abode Valley, Potheri", "Residential", 12.8199, 80.0400, "AREA"),
            p("Guduvanchery", "Town", 12.8450, 80.0600, "AREA"),
            p("Kattankulathur Railway Station", "Kattankulathur", 12.8085, 80.0510, "STATION"),
            p("Chengalpattu Junction", "Railway station", 12.6925, 79.9770, "STATION"),
            p("Mahindra World City", "Chengalpattu", 12.7380, 79.9890, "AREA"),
            p("Kilambakkam Bus Terminus (KCBT)", "Bus terminal", 12.8730, 80.0830, "BUS"),
            p("Vandalur", "Near Arignar Anna Zoo", 12.8793, 80.0819, "AREA"),
            p("Tambaram Railway Station", "Tambaram", 12.9249, 80.1000, "STATION"),
            p("Chromepet", "GST Road", 12.9516, 80.1462, "AREA"),
            p("Pallavaram", "GST Road", 12.9675, 80.1491, "AREA"),
            p("Chennai International Airport (MAA)", "Meenambakkam", 12.9941, 80.1709, "AIRPORT"),
            p("Guindy", "Kathipara Junction", 13.0067, 80.2206, "AREA"),
            p("Velachery", "South Chennai", 12.9815, 80.2180, "AREA"),
            p("Sholinganallur, OMR", "IT corridor", 12.9010, 80.2279, "AREA"),
            p("T. Nagar", "Shopping district", 13.0418, 80.2341, "AREA"),
            p("Chennai Egmore", "Railway station", 13.0780, 80.2610, "STATION"),
            p("Chennai Central (MGR Central)", "Railway station", 13.0827, 80.2752, "STATION"),
            p("CMBT Koyambedu", "Bus terminal", 13.0694, 80.1948, "BUS"),
            p("Anna Nagar", "West Chennai", 13.0850, 80.2101, "AREA"),
            p("Marina Beach", "Triplicane", 13.0500, 80.2824, "AREA"));

    private final AppProperties.Geocoding cfg;
    private final RestClient client;
    private final Map<String, List<PlaceDto>> cache = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<PlaceDto>> e) {
            return size() > 500;
        }
    });
    private long lastCallMs = 0;

    public PlaceService(AppProperties props, RestClient.Builder builder) {
        this.cfg = props.geocoding();
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(3000);
        rf.setReadTimeout(4000);
        this.client = builder.clone().requestFactory(rf).baseUrl(cfg.nominatimBaseUrl())
                .defaultHeader("User-Agent", cfg.userAgent()).defaultHeader("Accept-Language", "en").build();
    }

    private static PlaceDto p(String name, String desc, double lat, double lng, String category) {
        return new PlaceDto(name, desc, new LatLng(lat, lng), category, "CURATED");
    }

    public List<PlaceDto> popular() {
        return POPULAR;
    }

    public List<PlaceDto> search(String query) {
        String q = query == null ? "" : query.trim();
        if (q.length() < 2) return POPULAR.subList(0, 8);
        String needle = q.toLowerCase(Locale.ROOT);
        List<PlaceDto> out = new ArrayList<>(POPULAR.stream()
                .filter(p -> p.name().toLowerCase(Locale.ROOT).contains(needle) || p.description().toLowerCase(Locale.ROOT).contains(needle))
                .limit(5).toList());
        if (cfg.enabled() && q.length() >= 3) {
            for (PlaceDto p : nominatim(needle)) {
                boolean dup = out.stream().anyMatch(o -> o.name().equalsIgnoreCase(p.name()));
                if (!dup && out.size() < 8) out.add(p);
            }
        }
        return out;
    }

    private List<PlaceDto> nominatim(String q) {
        List<PlaceDto> cached = cache.get(q);
        if (cached != null) return cached;
        synchronized (this) {
            long wait = 1000 - (System.currentTimeMillis() - lastCallMs);
            if (wait > 0) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return List.of();
                }
            }
            lastCallMs = System.currentTimeMillis();
        }
        try {
            String uri = UriComponentsBuilder.fromPath("/search").queryParam("format", "jsonv2").queryParam("q", q)
                    .queryParam("countrycodes", "in").queryParam("viewbox", "79.80,13.30,80.40,12.50")
                    .queryParam("bounded", 1).queryParam("limit", 6).build().toUriString();
            JsonNode arr = client.get().uri(uri).retrieve().body(JsonNode.class);
            List<PlaceDto> res = new ArrayList<>();
            if (arr != null) {
                for (JsonNode n : arr) {
                    String display = n.path("display_name").asText();
                    String[] parts = display.split(",");
                    String name = n.path("name").asText(parts[0]).isBlank() ? parts[0].trim() : n.path("name").asText(parts[0]).trim();
                    String desc = parts.length > 2 ? (parts[1].trim() + ", " + parts[2].trim()) : display;
                    res.add(new PlaceDto(name, desc, new LatLng(n.path("lat").asDouble(), n.path("lon").asDouble()),
                            n.path("type").asText("place").toUpperCase(Locale.ROOT), "OPENSTREETMAP"));
                }
            }
            cache.put(q, res);
            return res;
        } catch (Exception e) {
            log.debug("Nominatim lookup failed: {}", e.getMessage());
            return List.of();
        }
    }
}
