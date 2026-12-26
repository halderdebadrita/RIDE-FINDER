package com.ridefinder.places;

import com.ridefinder.common.LatLng;
import com.ridefinder.routing.RouteResult;
import com.ridefinder.routing.RoutingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/places")
@Tag(name = "Places & routing")
public class PlaceController {
    private final PlaceService places;
    private final RoutingService routing;

    public PlaceController(PlaceService places, RoutingService routing) {
        this.places = places;
        this.routing = routing;
    }

    @GetMapping("/popular")
    public List<PlaceService.PlaceDto> popular() {
        return places.popular();
    }

    @GetMapping("/search")
    public List<PlaceService.PlaceDto> search(@RequestParam(defaultValue = "") String q) {
        return places.search(q.length() > 100 ? q.substring(0, 100) : q);
    }

    public record RoutePreviewRequest(@NotNull @Valid LatLng from, @NotNull @Valid LatLng to) {}

    public record RoutePreviewDto(double distanceKm, int durationMin, String source, List<double[]> route) {}

    /** Route preview for the "post a ride" form (distance helps the host estimate the fare). */
    @PostMapping("/route-preview")
    public RoutePreviewDto preview(@Valid @RequestBody RoutePreviewRequest req) {
        RouteResult r = routing.route(req.from(), req.to());
        return new RoutePreviewDto(Math.round(r.distanceM() / 100.0) / 10.0, (int) Math.round(r.durationS() / 60),
                r.source().name(), r.geometry().stream().map(p -> new double[]{p.lat(), p.lng()}).toList());
    }
}
