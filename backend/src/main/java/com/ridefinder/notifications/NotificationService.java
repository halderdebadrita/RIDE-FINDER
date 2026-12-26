package com.ridefinder.notifications;

import com.ridefinder.common.AfterCommit;
import com.ridefinder.common.ApiException;
import com.ridefinder.common.AppProperties;
import com.ridefinder.common.PageResponse;
import com.ridefinder.email.EmailRequestedEvent;
import com.ridefinder.users.User;
import com.ridefinder.users.UserPreferences;
import com.ridefinder.users.UserPreferencesRepository;
import com.ridefinder.users.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationService {
    private final NotificationRepository repo;
    private final UserRepository users;
    private final UserPreferencesRepository preferences;
    private final ApplicationEventPublisher events;
    private final SimpMessagingTemplate messaging;
    private final AppProperties props;
    private final Clock clock;

    public NotificationService(NotificationRepository repo, UserRepository users, UserPreferencesRepository preferences,
                               ApplicationEventPublisher events, SimpMessagingTemplate messaging, AppProperties props,
                               Clock clock) {
        this.repo = repo;
        this.users = users;
        this.preferences = preferences;
        this.events = events;
        this.messaging = messaging;
        this.props = props;
        this.clock = clock;
    }

    public enum Channel { IN_APP, IN_APP_AND_EMAIL }

    public record NotificationDto(UUID id, String type, String title, String body, String link, UUID rideId,
                                  boolean read, Instant createdAt) {}

    /**
     * Creates an in-app notification (idempotent when {@code dedupeKey} is set), pushes it over WebSocket after
     * commit, and emails it when requested and allowed by the user's preferences.
     */
    @Transactional
    public boolean notify(UUID userId, String type, String title, String body, String link, UUID rideId,
                          String dedupeKey, Channel channel) {
        UUID id = UUID.randomUUID();
        int inserted = repo.insertIfAbsent(id, userId, type, title, body, link, rideId, dedupeKey);
        if (inserted == 0) return false;
        AfterCommit.run(() -> messaging.convertAndSendToUser(userId.toString(), "/queue/notifications",
                Map.of("id", id, "type", type, "title", title, "body", body, "link", link == null ? "" : link)));
        if (channel == Channel.IN_APP_AND_EMAIL) {
            UserPreferences p = preferences.findById(userId).orElse(null);
            boolean wantsEmail = p == null || ("RIDE_ALERT".equals(type) ? p.isRideAlerts() && p.isEmailNotifications() : p.isEmailNotifications());
            if (wantsEmail) {
                users.findById(userId).map(User::getEmail).ifPresent(email -> events.publishEvent(
                        new EmailRequestedEvent(email, title, body + (link == null ? "" : "\n\nOpen: " + props.publicUrl() + link)
                                + "\n\n- Ride Finder (manage emails in Settings)")));
            }
        }
        return true;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> list(UUID userId, boolean unreadOnly, int page, int size) {
        PageRequest pr = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        var result = unreadOnly ? repo.findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId, pr)
                : repo.findByUserIdOrderByCreatedAtDesc(userId, pr);
        return PageResponse.of(result, this::toDto);
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return repo.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationDto markRead(UUID userId, UUID id, boolean read) {
        Notification n = repo.findById(id).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Notification"));
        n.setReadAt(read ? (n.getReadAt() == null ? clock.instant() : n.getReadAt()) : null);
        return toDto(n);
    }

    @Transactional
    public int markAllRead(UUID userId) {
        return repo.markAllRead(userId, clock.instant());
    }

    private NotificationDto toDto(Notification n) {
        return new NotificationDto(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getLink(), n.getRideId(),
                n.getReadAt() != null, n.getCreatedAt());
    }
}
