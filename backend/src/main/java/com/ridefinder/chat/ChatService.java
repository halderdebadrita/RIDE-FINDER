package com.ridefinder.chat;

import com.ridefinder.common.AfterCommit;
import com.ridefinder.common.ApiException;
import com.ridefinder.requests.ParticipantRepository;
import com.ridefinder.rides.Ride;
import com.ridefinder.rides.RideRepository;
import com.ridefinder.safety.BlockedUserRepository;
import com.ridefinder.users.User;
import com.ridefinder.users.UserMapper;
import com.ridefinder.users.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Private per-ride group chat. Only the host and confirmed participants can read or write. */
@Service
public class ChatService {
    private final MessageRepository messages;
    private final RideRepository rides;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final UserMapper userMapper;
    private final SimpMessagingTemplate messaging;

    public ChatService(MessageRepository messages, RideRepository rides, ParticipantRepository participants,
                       UserRepository users, UserMapper userMapper, SimpMessagingTemplate messaging,
                       BlockedUserRepository ignored) {
        this.messages = messages;
        this.rides = rides;
        this.participants = participants;
        this.users = users;
        this.userMapper = userMapper;
        this.messaging = messaging;
    }

    public record SenderDto(UUID id, String fullName, String avatarUrl) {}

    public record MessageDto(UUID id, UUID rideId, SenderDto sender, String kind, String body, Instant createdAt) {}

    public static String topic(UUID rideId) {
        return "/topic/rides/" + rideId;
    }

    @Transactional(readOnly = true)
    public boolean canAccess(UUID rideId, UUID userId) {
        return rides.findById(rideId)
                .map(r -> r.getHost().getId().equals(userId) || participants.isMember(rideId, userId))
                .orElse(false);
    }

    public void requireAccess(UUID rideId, UUID userId) {
        if (!canAccess(rideId, userId)) {
            throw ApiException.forbidden("Only the host and confirmed riders can use this ride's chat");
        }
    }

    @Transactional(readOnly = true)
    public List<MessageDto> history(UUID rideId, UUID userId, Instant before, int limit) {
        requireAccess(rideId, userId);
        List<Message> page = messages.history(rideId, before == null ? Instant.now().plusSeconds(60) : before,
                PageRequest.of(0, Math.min(100, Math.max(1, limit))));
        List<MessageDto> out = new ArrayList<>(page.stream().map(this::toDto).toList());
        Collections.reverse(out);
        return out;
    }

    @Transactional
    public MessageDto send(UUID rideId, UUID userId, String body) {
        String text = body == null ? "" : body.strip();
        if (text.isEmpty() || text.length() > 1000) {
            throw ApiException.badRequest("INVALID_MESSAGE", "Messages must be 1-1000 characters");
        }
        requireAccess(rideId, userId);
        Ride ride = rides.findById(rideId).orElseThrow(() -> ApiException.notFound("Ride"));
        if (ride.getStatus() == com.ridefinder.rides.RideStatus.CANCELLED) {
            throw ApiException.badRequest("CHAT_CLOSED", "This ride was cancelled; the chat is read-only");
        }
        User sender = users.getReferenceById(userId);
        Message m = new Message();
        m.setRideId(rideId);
        m.setSender(sender);
        m.setKind("TEXT");
        m.setBody(text);
        messages.saveAndFlush(m);
        MessageDto dto = toDto(m);
        AfterCommit.run(() -> messaging.convertAndSend(topic(rideId), dto));
        return dto;
    }

    /** System events (joins, leaves, ride updates) are written to the chat and broadcast after commit. */
    @Transactional
    public void postSystem(UUID rideId, String text) {
        Message m = new Message();
        m.setRideId(rideId);
        m.setKind("SYSTEM");
        m.setBody(text.length() > 1000 ? text.substring(0, 1000) : text);
        messages.save(m);
        MessageDto dto = new MessageDto(m.getId(), rideId, null, "SYSTEM", m.getBody(), Instant.now());
        AfterCommit.run(() -> messaging.convertAndSend(topic(rideId), dto));
    }

    private MessageDto toDto(Message m) {
        User s = m.getSender();
        SenderDto sender = s == null ? null : new SenderDto(s.getId(), s.getFullName(), userMapper.avatarUrl(s.getAvatarPath()));
        return new MessageDto(m.getId(), m.getRideId(), sender, m.getKind(), m.getBody(),
                m.getCreatedAt() == null ? Instant.now() : m.getCreatedAt());
    }
}
