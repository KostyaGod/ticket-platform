package dev.kostya.ticketplatform.gateway.security;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.GatewayHeaders;
import dev.kostya.ticketplatform.gateway.config.GatewayProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveHashOperations;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthGatewayFilterTest {

    private static final String ACCESS_SECRET_BASE64 = Base64.getEncoder()
            .encodeToString("test-jwt-access-secret-key-at-least-32-bytes".getBytes(StandardCharsets.UTF_8));
    private static final String INTERNAL_SECRET = "test-internal-secret";

    @Mock
    private ReactiveStringRedisTemplate redisTemplate;
    @Mock
    private ReactiveHashOperations<String, String, String> hashOperations;

    private JwtAuthGatewayFilter filter;
    private SecretKey accessKey;

    @BeforeEach
    void setUp() {
        GatewayProperties properties = new GatewayProperties();
        properties.getSecurity().setJwtAccessSecret(ACCESS_SECRET_BASE64);
        properties.getSecurity().setInternalSecret(INTERNAL_SECRET);
        properties.getSecurity().setAccessCookieName("access_token");

        GatewayErrorWriter errorWriter = new GatewayErrorWriter(JsonMapper.builder().build());
        filter = new JwtAuthGatewayFilter(properties, redisTemplate, errorWriter);
        accessKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(ACCESS_SECRET_BASE64));
    }

    @Test
    void filter_publicRoute_stripsSpoofedSensitiveHeadersAndAllowsAnonymous() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/events/catalog")
                .header(GatewayHeaders.INTERNAL_SECRET, "spoofed-secret")
                .header(GatewayHeaders.USER_ID, "1")
                .header(GatewayHeaders.USER_ROLE, "ROLE_ADMIN")
                .header(GatewayHeaders.USER_SCOPES, "ORG:1:ADMIN")
                .header(GatewayHeaders.SESSION_ID, UUID.randomUUID().toString())
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertNotNull(forwarded.get());
        HttpHeaders headers = forwarded.get().getRequest().getHeaders();
        for (String sensitive : GatewayHeaders.SENSITIVE_HEADERS) {
            assertNull(headers.getFirst(sensitive), "Expected header to be stripped: " + sensitive);
        }
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void filter_privateRouteWithoutToken_returnsUnauthorized() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/orders/my/tickets").build()
        );
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNull(forwarded.get());
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void filter_postToPublicGetOnlyRouteWithoutToken_returnsUnauthorized() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/events/catalog").build()
        );

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void filter_authLoginRouteWithoutToken_allowsRequest() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/auth/login").build()
        );
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNotNull(forwarded.get());
    }

    @Test
    void filter_clientBearerToken_forwardsTrustedHeadersWithoutRedisLookup() {
        UUID sessionId = UUID.randomUUID();
        String token = buildToken(42L, Role.ROLE_CLIENT, sessionId);

        MockServerHttpRequest request = MockServerHttpRequest.get("/orders/my/tickets")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNotNull(forwarded.get());
        HttpHeaders headers = forwarded.get().getRequest().getHeaders();
        assertEquals(INTERNAL_SECRET, headers.getFirst(GatewayHeaders.INTERNAL_SECRET));
        assertEquals("42", headers.getFirst(GatewayHeaders.USER_ID));
        assertEquals(Role.ROLE_CLIENT.name(), headers.getFirst(GatewayHeaders.USER_ROLE));
        assertEquals("", headers.getFirst(GatewayHeaders.USER_SCOPES));
        assertEquals(sessionId.toString(), headers.getFirst(GatewayHeaders.SESSION_ID));
        assertEquals(Long.valueOf(42L), forwarded.get().<Long>getAttribute(JwtAuthGatewayFilter.ATTR_USER_ID));
        assertEquals(Role.ROLE_CLIENT, forwarded.get().getAttribute(JwtAuthGatewayFilter.ATTR_USER_ROLE));
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void filter_staffCookieTokenWithValidRedisSnapshot_forwardsScopes() {
        UUID sessionId = UUID.randomUUID();
        String token = buildToken(7L, Role.ROLE_STAFF, sessionId);

        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries("auth:access:7")).thenReturn(Flux.fromIterable(Map.of(
                "active", "true",
                "role", Role.ROLE_STAFF.name(),
                "scopes", "10:20:CASHIER"
        ).entrySet()));

        MockServerHttpRequest request = MockServerHttpRequest.get("/orders")
                .cookie(new HttpCookie("access_token", token))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNotNull(forwarded.get());
        HttpHeaders headers = forwarded.get().getRequest().getHeaders();
        assertEquals("7", headers.getFirst(GatewayHeaders.USER_ID));
        assertEquals(Role.ROLE_STAFF.name(), headers.getFirst(GatewayHeaders.USER_ROLE));
        assertEquals("10:20:CASHIER", headers.getFirst(GatewayHeaders.USER_SCOPES));
        assertEquals(Long.valueOf(7L), forwarded.get().<Long>getAttribute(JwtAuthGatewayFilter.ATTR_USER_ID));
        assertEquals(Role.ROLE_STAFF, forwarded.get().getAttribute(JwtAuthGatewayFilter.ATTR_USER_ROLE));
    }

    @Test
    void filter_staffWithInactiveRedisSnapshot_returnsUnauthorized() {
        UUID sessionId = UUID.randomUUID();
        String token = buildToken(7L, Role.ROLE_STAFF, sessionId);

        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries("auth:access:7")).thenReturn(Flux.fromIterable(Map.of(
                "active", "false",
                "role", Role.ROLE_STAFF.name(),
                "scopes", "10:20:CASHIER"
        ).entrySet()));

        MockServerHttpRequest request = MockServerHttpRequest.get("/orders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNull(forwarded.get());
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void filter_staffWithRoleMismatchInRedis_returnsUnauthorized() {
        UUID sessionId = UUID.randomUUID();
        String token = buildToken(7L, Role.ROLE_ADMIN, sessionId);

        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries("auth:access:7")).thenReturn(Flux.fromIterable(Map.of(
                "active", "true",
                "role", Role.ROLE_STAFF.name(),
                "scopes", ""
        ).entrySet()));

        MockServerHttpRequest request = MockServerHttpRequest.get("/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNull(forwarded.get());
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    private String buildToken(Long userId, Role role, UUID sessionId) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("role", role.name())
                .claim("session", sessionId.toString())
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(accessKey)
                .compact();
    }
}
