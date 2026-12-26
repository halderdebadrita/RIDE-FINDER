package com.ridefinder.notifications;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    Page<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Notification> findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    long countByUserIdAndReadAtIsNull(UUID userId);

    /** Idempotent insert: a repeated dedupe key for the same user is silently ignored. */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into notifications (id, user_id, type, title, body, link, ride_id, dedupe_key, created_at)
            values (:id, :userId, :type, :title, :body, :link, :rideId, :dedupeKey, now())
            on conflict (user_id, dedupe_key) where dedupe_key is not null do nothing
            """)
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") UUID userId, @Param("type") String type,
                       @Param("title") String title, @Param("body") String body, @Param("link") String link,
                       @Param("rideId") UUID rideId, @Param("dedupeKey") String dedupeKey);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.userId = :userId and n.readAt is null")
    int markAllRead(@Param("userId") UUID userId, @Param("now") Instant now);
}
