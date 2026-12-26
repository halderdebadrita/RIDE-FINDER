package com.ridefinder.rides;

import java.util.UUID;

/** Published when a ride is created; consumed after commit to alert students with matching saved routes. */
public record RidePublishedEvent(UUID rideId) {
}
