package com.ridefinder.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    @Query("select m from Message m left join fetch m.sender where m.rideId = :rideId and m.createdAt < :before order by m.createdAt desc")
    List<Message> history(@Param("rideId") UUID rideId, @Param("before") Instant before, Pageable pageable);
}
