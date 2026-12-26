package com.ridefinder.chat;

import com.ridefinder.security.AuthUser;
import com.ridefinder.security.UserAuthenticator;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Server-side authorisation for every STOMP frame:
 * <ul>
 *   <li>CONNECT must carry a valid access token ({@code Authorization: Bearer ...}) of a verified, active user.</li>
 *   <li>SUBSCRIBE to {@code /topic/rides/{id}} requires ride membership (host or confirmed rider), checked in the DB.</li>
 *   <li>SUBSCRIBE is otherwise allowed only to the caller's own {@code /user/queue/...} destinations.</li>
 *   <li>SEND is allowed only to {@code /app/rides/{id}/messages} for members (re-checked by the service).</li>
 * </ul>
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {
    private static final Pattern RIDE_TOPIC = Pattern.compile("^/topic/rides/([0-9a-fA-F-]{36})$");
    private static final Pattern RIDE_SEND = Pattern.compile("^/app/rides/([0-9a-fA-F-]{36})/messages$");

    private final UserAuthenticator authenticator;
    private final ChatService chat;

    public StompAuthInterceptor(UserAuthenticator authenticator, @Lazy ChatService chat) {
        this.authenticator = authenticator;
        this.chat = chat;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor acc = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (acc == null || acc.getCommand() == null) return message;
        StompCommand cmd = acc.getCommand();
        switch (cmd) {
            case CONNECT -> {
                String header = acc.getFirstNativeHeader("Authorization");
                if (header == null || !header.startsWith("Bearer ")) throw new MessageDeliveryException("Unauthorized");
                UserAuthenticator.Result r = authenticator.authenticate(header.substring(7).trim());
                if (r.outcome() != UserAuthenticator.Outcome.OK || !r.user().verified()) {
                    throw new MessageDeliveryException("Unauthorized");
                }
                acc.setUser(new UsernamePasswordAuthenticationToken(r.user(), null, r.authorities()));
            }
            case SUBSCRIBE -> {
                UUID userId = userId(acc.getUser());
                String dest = acc.getDestination() == null ? "" : acc.getDestination();
                Matcher m = RIDE_TOPIC.matcher(dest);
                if (m.matches()) {
                    if (!chat.canAccess(UUID.fromString(m.group(1)), userId)) throw new MessageDeliveryException("Forbidden");
                } else if (!dest.startsWith("/user/queue/")) {
                    throw new MessageDeliveryException("Forbidden");
                }
            }
            case SEND -> {
                UUID userId = userId(acc.getUser());
                String dest = acc.getDestination() == null ? "" : acc.getDestination();
                Matcher m = RIDE_SEND.matcher(dest);
                if (!m.matches() || !chat.canAccess(UUID.fromString(m.group(1)), userId)) {
                    throw new MessageDeliveryException("Forbidden");
                }
            }
            default -> { }
        }
        return message;
    }

    private static UUID userId(Principal p) {
        if (p instanceof UsernamePasswordAuthenticationToken t && t.getPrincipal() instanceof AuthUser au) return au.id();
        throw new MessageDeliveryException("Unauthorized");
    }
}
