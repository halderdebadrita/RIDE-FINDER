package com.ridefinder.requests;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParticipantRepository extends JpaRepository<Participant, UUID> {
    @Query("select p from Participant p join fetch p.user where p.ride.id = :rideId and p.status in ('CONFIRMED','COMPLETED') order by p.joinedAt")
    List<Participant> findActiveByRide(@Param("rideId") UUID rideId);

    @Query("select p from Participant p where p.ride.id = :rideId and p.user.id = :userId and p.status in ('CONFIRMED','COMPLETED')")
    Optional<Participant> findActive(@Param("rideId") UUID rideId, @Param("userId") UUID userId);

    @Query("select count(p) > 0 from Participant p where p.ride.id = :rideId and p.user.id = :userId and p.status in ('CONFIRMED','COMPLETED')")
    boolean isMember(@Param("rideId") UUID rideId, @Param("userId") UUID userId);

    @Query("select p from Participant p join fetch p.ride r join fetch r.host where p.user.id = :userId order by r.departureTime desc")
    List<Participant> findByUser(@Param("userId") UUID userId);

    @Query("select count(p) from Participant p where p.status in ('CONFIRMED','COMPLETED')")
    long countActive();
}
