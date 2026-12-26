package com.ridefinder.rides;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RideRepository extends JpaRepository<Ride, UUID> {

    /** Row lock used by every seat-changing operation so concurrent accepts serialise on the ride. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Ride r where r.id = :id")
    Optional<Ride> findByIdForUpdate(@Param("id") UUID id);

    @Query("select r from Ride r join fetch r.host where r.id = :id")
    Optional<Ride> findWithHost(@Param("id") UUID id);

    /** Open or full rides whose departure was before {@code before}: candidates for automatic expiry. */
    @Query("select r.id from Ride r where r.status in ('OPEN','FULL') and r.departureTime < :before")
    List<UUID> findActiveIdsDepartedBefore(@Param("before") Instant before);

    /** Started rides that were never marked complete. */
    @Query("select r.id from Ride r where r.status = 'IN_PROGRESS' and r.departureTime < :before")
    List<UUID> findInProgressIdsDepartedBefore(@Param("before") Instant before);

    /** Open or full rides departing in the half-open window (from, to]. */
    @Query("select r from Ride r join fetch r.host where r.status in ('OPEN','FULL') and r.departureTime > :from and r.departureTime <= :to")
    List<Ride> findActiveDepartingBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select r from Ride r join fetch r.host where r.id in :ids")
    List<Ride> findAllWithHost(@Param("ids") Collection<UUID> ids);

    @Query(value = "select r from Ride r join fetch r.host where r.host.id = :hostId order by r.departureTime desc",
            countQuery = "select count(r) from Ride r where r.host.id = :hostId")
    Page<Ride> findByHost(@Param("hostId") UUID hostId, Pageable pageable);

    @Query(value = """
            select r from Ride r join fetch r.host h
            where r.status in ('OPEN', 'FULL') and r.departureTime >= :from and r.departureTime < :to
              and (:vehicle is null or r.vehicleType = :vehicle)
              and (r.womenOnly = false or :womenEligible = true or h.id = :viewerId)
              and h.id not in (select b.blockedId from BlockedUser b where b.blockerId = :viewerId)
              and h.id not in (select b.blockerId from BlockedUser b where b.blockedId = :viewerId)
            order by r.departureTime asc
            """,
            countQuery = """
            select count(r) from Ride r join r.host h
            where r.status in ('OPEN', 'FULL') and r.departureTime >= :from and r.departureTime < :to
              and (:vehicle is null or r.vehicleType = :vehicle)
              and (r.womenOnly = false or :womenEligible = true or h.id = :viewerId)
              and h.id not in (select b.blockedId from BlockedUser b where b.blockerId = :viewerId)
              and h.id not in (select b.blockerId from BlockedUser b where b.blockedId = :viewerId)
            """)
    Page<Ride> browse(@Param("from") Instant from, @Param("to") Instant to, @Param("vehicle") VehicleType vehicle,
                      @Param("womenEligible") boolean womenEligible, @Param("viewerId") UUID viewerId,
                      Pageable pageable);

    @Query("""
            select count(r) > 0 from Ride r where r.host.id = :hostId and r.status in ('OPEN', 'FULL', 'IN_PROGRESS')
              and r.departureTime between :from and :to and (:excludeId is null or r.id <> :excludeId)
            """)
    boolean hostHasRideBetween(@Param("hostId") UUID hostId, @Param("from") Instant from, @Param("to") Instant to,
                               @Param("excludeId") UUID excludeId);

    /** Projection of the spatial candidate search. */
    interface MatchRow {
        UUID getId();
        double getPickupFraction();
        double getDropoffFraction();
        double getPickupGapM();
        double getDropoffGapM();
    }

    /**
     * Spatial pre-filter for matching. The geometry {@code ST_DWithin} (degrees) uses the GiST index; the geography
     * {@code ST_DWithin} (metres) then applies the exact distance limit. Fractions are positions along the host route
     * (0 = host origin, 1 = host destination).
     */
    @Query(nativeQuery = true, value = """
            with q as (
              select ST_SetSRID(ST_MakePoint(:pickupLng, :pickupLat), 4326) as pu,
                     ST_SetSRID(ST_MakePoint(:dropLng, :dropLat), 4326) as dr
            )
            select r.id as id,
                   ST_LineLocatePoint(r.route, q.pu) as pickupFraction,
                   ST_LineLocatePoint(r.route, q.dr) as dropoffFraction,
                   ST_Distance(r.route::geography, q.pu::geography) as pickupGapM,
                   ST_Distance(r.route::geography, q.dr::geography) as dropoffGapM
            from rides r, q
            where r.status = 'OPEN'
              and r.seats_available >= :seats
              and r.departure_time between :fromTime and :toTime
              and r.host_id <> :riderId
              and (r.women_only = false or :womenEligible)
              and not exists (select 1 from blocked_users b
                              where (b.blocker_id = r.host_id and b.blocked_id = :riderId)
                                 or (b.blocker_id = :riderId and b.blocked_id = r.host_id))
              and not exists (select 1 from ride_participants p
                              where p.ride_id = r.id and p.user_id = :riderId and p.status = 'CONFIRMED')
              and ST_DWithin(r.route, q.pu, :pickupDeg)
              and ST_DWithin(r.route, q.dr, :dropDeg)
              and ST_DWithin(r.route::geography, q.pu::geography, :maxPickupM)
              and ST_DWithin(r.route::geography, q.dr::geography, :maxDropM)
            order by abs(extract(epoch from (r.departure_time - cast(:preferred as timestamptz))))
            limit :lim
            """)
    List<MatchRow> findMatchCandidates(@Param("pickupLat") double pickupLat, @Param("pickupLng") double pickupLng,
                                       @Param("dropLat") double dropLat, @Param("dropLng") double dropLng,
                                       @Param("seats") int seats, @Param("fromTime") Instant fromTime,
                                       @Param("toTime") Instant toTime, @Param("preferred") Instant preferred,
                                       @Param("riderId") UUID riderId, @Param("womenEligible") boolean womenEligible,
                                       @Param("pickupDeg") double pickupDeg, @Param("dropDeg") double dropDeg,
                                       @Param("maxPickupM") double maxPickupM, @Param("maxDropM") double maxDropM,
                                       @Param("lim") int limit);

    /** Locates arbitrary pickup/drop-off points on one ride's route (used to validate join requests server-side). */
    @Query(nativeQuery = true, value = """
            with q as (
              select ST_SetSRID(ST_MakePoint(:pickupLng, :pickupLat), 4326) as pu,
                     ST_SetSRID(ST_MakePoint(:dropLng, :dropLat), 4326) as dr
            )
            select r.id as id,
                   ST_LineLocatePoint(r.route, q.pu) as pickupFraction,
                   ST_LineLocatePoint(r.route, q.dr) as dropoffFraction,
                   ST_Distance(r.route::geography, q.pu::geography) as pickupGapM,
                   ST_Distance(r.route::geography, q.dr::geography) as dropoffGapM
            from rides r, q where r.id = :rideId
            """)
    Optional<MatchRow> locateOnRoute(@Param("rideId") UUID rideId, @Param("pickupLat") double pickupLat,
                                     @Param("pickupLng") double pickupLng, @Param("dropLat") double dropLat,
                                     @Param("dropLng") double dropLng);

    long countByStatus(RideStatus status);

    @Query("select count(r) from Ride r where r.status in ('OPEN','FULL','IN_PROGRESS')")
    long countActive();

    @Query(value = "select r from Ride r join fetch r.host where (:status is null or r.status = :status) order by r.departureTime desc",
            countQuery = "select count(r) from Ride r where (:status is null or r.status = :status)")
    Page<Ride> adminList(@Param("status") RideStatus status, Pageable pageable);

    interface PopularRoute {
        String getOriginName();
        String getDestinationName();
        long getRides();
    }

    @Query(nativeQuery = true, value = """
            select origin_name as originName, destination_name as destinationName, count(*) as rides
            from rides group by origin_name, destination_name order by count(*) desc limit 5
            """)
    List<PopularRoute> popularRoutes();
}
