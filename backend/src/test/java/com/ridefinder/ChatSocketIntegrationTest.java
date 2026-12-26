package com.ridefinder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Exercises the real STOMP endpoint: membership is enforced on CONNECT, SUBSCRIBE and SEND. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChatSocketIntegrationTest extends IntegrationTest {
    @LocalServerPort int port;
    private final WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());

    {
        client.setMessageConverter(new StringMessageConverter() {
            {
                addSupportedMimeTypes(org.springframework.util.MimeTypeUtils.APPLICATION_JSON);
            }
        });
    }

    @AfterEach
    void stop() {
        client.stop();
    }

    /** Records ERROR frames and transport failures so tests can assert the server refused something. */
    static class Handler extends StompSessionHandlerAdapter {
        final CompletableFuture<String> refused = new CompletableFuture<>();

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            refused.complete("ERROR " + headers.getFirst("message"));
        }

        @Override
        public void handleTransportError(StompSession session, Throwable exception) {
            refused.complete("TRANSPORT " + exception.getClass().getSimpleName());
        }

        @Override
        public void handleException(StompSession s, StompCommand c, StompHeaders h, byte[] p, Throwable e) {
            refused.complete("EXCEPTION " + e.getMessage());
        }
    }

    private StompSession connect(String token, Handler handler) throws Exception {
        StompHeaders connect = new StompHeaders();
        if (token != null) connect.add("Authorization", "Bearer " + token);
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connect, handler)
                .get(10, TimeUnit.SECONDS);
    }

    private static StompHeaders jsonSend(String dest) {
        StompHeaders h = new StompHeaders();
        h.setDestination(dest);
        h.setContentType(org.springframework.util.MimeTypeUtils.APPLICATION_JSON);
        return h;
    }

    private BlockingQueue<String> subscribe(StompSession session, String dest) {
        BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        session.subscribe(dest, new StompSessionHandlerAdapter() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                inbox.add((String) payload);
            }
        });
        return inbox;
    }

    @Test
    void membersReceiveMessagesAndOutsidersAreRefused() throws Exception {
        TestUser host = student("wshost", "MALE");
        TestUser rider = student("wsrider", "FEMALE");
        TestUser outsider = student("wsoutsider", "MALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 2);
        postJson("/api/v1/requests/" + request(rider, ride, POTHERI, AIRPORT) + "/accept", host.token(), null, 200);

        // Member: subscribes and receives a message sent over the socket by another member.
        StompSession riderSession = connect(rider.token(), new Handler());
        BlockingQueue<String> riderInbox = subscribe(riderSession, "/topic/rides/" + ride);
        StompSession hostSession = connect(host.token(), new Handler());
        Thread.sleep(300); // let the SUBSCRIBE frame be processed before sending
        hostSession.send(jsonSend("/app/rides/" + ride + "/messages"), json.writeValueAsString(Map.of("body", "Meet at gate 1")));
        String received = riderInbox.poll(10, TimeUnit.SECONDS);
        assertThat(received).contains("Meet at gate 1");

        // Outsider: authenticated, but SUBSCRIBE to the ride topic is refused and nothing is delivered.
        Handler outsiderHandler = new Handler();
        StompSession outsiderSession = connect(outsider.token(), outsiderHandler);
        BlockingQueue<String> outsiderInbox = subscribe(outsiderSession, "/topic/rides/" + ride);
        assertThat(outsiderHandler.refused.get(10, TimeUnit.SECONDS)).isNotBlank();
        postJson("/api/v1/rides/" + ride + "/messages", host.token(), Map.of("body", "second"), 201);
        assertThat(riderInbox.poll(10, TimeUnit.SECONDS)).contains("second");
        assertThat(outsiderInbox.poll(1, TimeUnit.SECONDS)).isNull();

        // Outsider SEND is refused and never stored.
        Handler sendHandler = new Handler();
        StompSession outsiderSend = connect(outsider.token(), sendHandler);
        outsiderSend.send(jsonSend("/app/rides/" + ride + "/messages"), json.writeValueAsString(Map.of("body", "let me in")));
        assertThat(sendHandler.refused.get(10, TimeUnit.SECONDS)).isNotBlank();
        assertThat(jdbc.queryForObject("select count(*) from messages where body = 'let me in'", Integer.class)).isZero();
    }

    @Test
    void notificationsArePushedToTheirOwnerOnly() throws Exception {
        TestUser host = student("pushhost", "MALE");
        TestUser rider = student("pushrider", "FEMALE");
        TestUser other = student("pushother", "MALE");
        UUID ride = createRide(host, POTHERI, AIRPORT, 2);

        BlockingQueue<String> hostInbox = subscribe(connect(host.token(), new Handler()), "/user/queue/notifications");
        BlockingQueue<String> otherInbox = subscribe(connect(other.token(), new Handler()), "/user/queue/notifications");
        Thread.sleep(300);
        request(rider, ride, POTHERI, AIRPORT);

        String pushed = hostInbox.poll(10, TimeUnit.SECONDS);
        assertThat(pushed).isNotNull().contains(ride.toString());
        assertThat(otherInbox.poll(1, TimeUnit.SECONDS)).isNull();
    }

    @Test
    void connectWithoutValidTokenIsRejected() {
        assertThatThrownBy(() -> connect(null, new Handler())).isInstanceOf(ExecutionException.class);
        assertThatThrownBy(() -> connect("not-a-jwt", new Handler())).isInstanceOf(ExecutionException.class);
    }
}
