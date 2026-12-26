package com.ridefinder.safety;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripShareRepository extends JpaRepository<TripShare, UUID> {
    Optional<TripShare> findByTokenHash(String tokenHash);

    List<TripShare> findByUserIdAndRideIdOrderByCreatedAtDesc(UUID userId, UUID rideId);
}
