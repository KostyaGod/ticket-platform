package dev.kostya.ticketplatform.gateway.security;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.gateway.config.GatewayProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class QueueTokenGatewayFilterTest {

    private static final String TOKEN_SECRET = "waiting-room-test-secret-key-at-least-32-bytes";

    private GatewayProperties properties;
    private QueueTokenGatewayFilter filter;
    private SecretKey queueTokenKey;

    @BeforeEach
    void setUp() {
        properties = new GatewayProperties();
        properties.getWaitingRoom().setEnabled(true);
        properties.getWaitingRoom().setTokenSecret(TOKEN_SECRET);

        GatewayErrorWriter errorWriter = new GatewayErrorWriter(JsonMapper.builder().build());
        filter = new QueueTokenGatewayFilter(properties, errorWriter);
        queueTokenKey = Keys.hmacShaKeyFor(TOKEN_SECRET.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void filter_waitingRoomDisabled_bypassesCheck() {
        properties.getWaitingRoom().setEnabled(false);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/tickets/sessions/10/seat-map").build()
        );
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNotNull(forwarded.get());
    }

    @Test
    void filter_unprotectedRoute_bypassesCheck() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/tickets/admin/sessions/10/seat-map").build()
        );
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNotNull(forwarded.get());
    }

    @Test
    void filter_adminOnProtectedRouteWithoutQueueToken_allowed() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/orders/sessions/10/checkout").build()
        );
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ID, 1L);
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ROLE, Role.ROLE_ADMIN);

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNotNull(forwarded.get());
    }

    @Test
    void filter_clientWithoutQueueTokenOnSeatMap_returnsForbidden() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/tickets/sessions/10/seat-map").build()
        );
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ID, 5L);
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ROLE, Role.ROLE_CLIENT);

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNull(forwarded.get());
        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
    }

    @Test
    void filter_clientWithTokenForWrongSession_returnsForbidden() {
        String token = buildQueueToken(5L, 99L);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/holds/sessions/10")
                        .header(QueueTokenGatewayFilter.QUEUE_TOKEN_HEADER, token)
                        .build()
        );
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ID, 5L);
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ROLE, Role.ROLE_CLIENT);

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
    }

    @Test
    void filter_clientWithTokenForWrongUser_returnsForbidden() {
        String token = buildQueueToken(777L, 10L);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/orders/sessions/10/checkout")
                        .header(QueueTokenGatewayFilter.QUEUE_TOKEN_HEADER, token)
                        .build()
        );
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ID, 5L);
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ROLE, Role.ROLE_CLIENT);

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
    }

    @Test
    void filter_clientWithValidQueueToken_allowed() {
        String token = buildQueueToken(5L, 10L);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/orders/sessions/10/checkout")
                        .header(QueueTokenGatewayFilter.QUEUE_TOKEN_HEADER, token)
                        .build()
        );
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ID, 5L);
        exchange.getAttributes().put(JwtAuthGatewayFilter.ATTR_USER_ROLE, Role.ROLE_CLIENT);

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNotNull(forwarded.get());
    }

    private String buildQueueToken(Long userId, Long sessionId) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("sid", sessionId)
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(queueTokenKey)
                .compact();
    }
}
