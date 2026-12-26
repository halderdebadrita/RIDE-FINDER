package com.ridefinder.reviews;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID> {
    @Query("select r.reviewee.id from Review r where r.rideId = :rideId and r.reviewer.id = :reviewerId")
    List<UUID> revieweesByReviewer(@Param("rideId") UUID rideId, @Param("reviewerId") UUID reviewerId);

    boolean existsByRideIdAndReviewerIdAndRevieweeId(UUID rideId, UUID reviewerId, UUID revieweeId);

    @Query(value = "select r from Review r join fetch r.reviewer where r.reviewee.id = :userId and r.hidden = false order by r.createdAt desc",
            countQuery = "select count(r) from Review r where r.reviewee.id = :userId and r.hidden = false")
    Page<Review> visibleFor(@Param("userId") UUID userId, Pageable pageable);

    @Query(value = "select r from Review r join fetch r.reviewer join fetch r.reviewee order by r.createdAt desc",
            countQuery = "select count(r) from Review r")
    Page<Review> adminList(Pageable pageable);
}
