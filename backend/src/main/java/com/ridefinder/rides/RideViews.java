package com.ridefinder.rides;

import com.ridefinder.common.GeoUtils;
import com.ridefinder.common.LatLng;
import com.ridefinder.common.Place;
import com.ridefinder.users.User;
import com.ridefinder.users.UserMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/** Maps ride entities to API views. Kept separate so services never leak entities to controllers. */
@Component
public class RideViews {
    private final UserMapper userMapper;

    public RideViews(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public RideDtos.HostDto host(User u) {
        return new RideDtos.HostDto(u.getId(), u.getFullName(), userMapper.avatarUrl(u.getAvatarPath()),
                u.getVerificationLevel(), u.averageRating(), u.getRatingCount(), u.getRidesCompleted(),
                Math.round(u.reliability() * 100) / 100.0, u.getDepartment());
    }

    public RideDtos.RideSummaryDto summary(Ride r) {
        LatLng o = GeoUtils.latLng(r.getOriginPoint());
        LatLng d = GeoUtils.latLng(r.getDestinationPoint());
        return new RideDtos.RideSummaryDto(r.getId(), host(r.getHost()), new Place(r.getOriginName(), o),
                new Place(r.getDestinationName(), d), r.getDepartureTime(), r.getFlexibilityMinutes(),
                r.getTotalSeats(), r.getSeatsAvailable(), r.getVehicleType(), r.getEstimatedFare(), r.isWomenOnly(),
                r.getStatus(), Math.round(r.getRouteDistanceM() / 100.0) / 10.0,
                (int) Math.round(r.getRouteDurationS() / 60.0), r.getRouteSource());
    }

    public List<double[]> route(Ride r) {
        return GeoUtils.toLatLngs(r.getRoute()).stream().map(p -> new double[]{
                Math.round(p.lat() * 1e5) / 1e5, Math.round(p.lng() * 1e5) / 1e5}).toList();
    }
}
