package com.ridefinder.savedroutes;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SavedRouteRepository extends JpaRepository<SavedRoute, UUID> {
    List<SavedRoute> findByUserIdOrderByCreatedAtDesc(UUID userId);

    long countByUserId(UUID userId);

    interface AlertRow {
        UUID getSavedRouteId();
        UUID getUserId();
        double getPickupFraction();
        double getDropoffFraction();
    }

    /** Saved routes whose start and end both lie near the given ride's road route. */
    @Query(nativeQuery = true, value = """
            select s.id as savedRouteId, s.user_id as userId,
                   ST_LineLocatePoint(r.route, s.origin_point) as pickupFraction,
                   ST_LineLocatePoint(r.route, s.destination_point) as dropoffFraction
            from saved_routes s join rides r on r.id = :rideId
            where s.alerts_enabled and s.user_id <> r.host_id
              and ST_DWithin(r.route::geography, s.origin_point::geography, :maxPickupM)
              and ST_DWithin(r.route::geography, s.destination_point::geography, :maxDropM)
            """)
    List<AlertRow> alertCandidates(@Param("rideId") UUID rideId, @Param("maxPickupM") double maxPickupM,
                                   @Param("maxDropM") double maxDropM);
}
