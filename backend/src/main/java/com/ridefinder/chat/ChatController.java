package com.ridefinder.chat;

import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Ride chat")
public class ChatController {
    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    public record SendMessageRequest(@NotBlank @Size(max = 1000) String body) {}

    @GetMapping("/api/v1/rides/{rideId}/messages")
    public List<ChatService.MessageDto> history(@CurrentUser AuthUser user, @PathVariable UUID rideId,
                                                @RequestParam(required = false) Instant before,
                                                @RequestParam(defaultValue = "50") int limit) {
        return chat.history(rideId, user.id(), before, limit);
    }

    /** REST fallback for sending (also used when the WebSocket is unavailable). */
    @PostMapping("/api/v1/rides/{rideId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatService.MessageDto send(@CurrentUser AuthUser user, @PathVariable UUID rideId,
                                       @Valid @RequestBody SendMessageRequest req) {
        return chat.send(rideId, user.id(), req.body());
    }

    /** STOMP: client SENDs to /app/rides/{rideId}/messages; authorisation is enforced again in the service. */
    @MessageMapping("/rides/{rideId}/messages")
    public void sendWs(@DestinationVariable UUID rideId, @Payload SendMessageRequest req, Principal principal) {
        if (principal == null) return;
        chat.send(rideId, UUID.fromString(principal.getName()), req.body());
    }
}
