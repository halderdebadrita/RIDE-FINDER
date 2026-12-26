package com.ridefinder.requests;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RideRequestRepository extends JpaRepository<RideRequest, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from RideRequest q where q.id = :id")
    Optional<RideRequest> findByIdForUpdate(@Param("id") UUID id);

    @Query("select q from RideRequest q join fetch q.rider where q.ride.id = :rideId order by q.createdAt desc")
    List<RideRequest> findByRide(@Param("rideId") UUID rideId);

    @Query("select q from RideRequest q join fetch q.ride r join fetch r.host where q.rider.id = :riderId order by q.createdAt desc")
    List<RideRequest> findByRider(@Param("riderId") UUID riderId);

    @Query("select q from RideRequest q where q.ride.id = :rideId and q.rider.id = :riderId and q.status in ('PENDING','ACCEPTED')")
    Optional<RideRequest> findActive(@Param("rideId") UUID rideId, @Param("riderId") UUID riderId);

    @Query("select q from RideRequest q where q.ride.id = :rideId and q.rider.id = :riderId order by q.createdAt desc limit 1")
    Optional<RideRequest> findLatest(@Param("rideId") UUID rideId, @Param("riderId") UUID riderId);

    @Query("select q from RideRequest q where q.ride.id = :rideId and q.status = 'PENDING'")
    List<RideRequest> findPending(@Param("rideId") UUID rideId);

    long countByStatus(RequestStatus status);

    @Query("select count(q) from RideRequest q where q.ride.id = :rideId and q.status = 'PENDING'")
    long countPending(@Param("rideId") UUID rideId);
}
