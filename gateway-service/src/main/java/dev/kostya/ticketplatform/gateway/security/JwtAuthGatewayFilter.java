package dev.kostya.ticketplatform.gateway.security;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.GatewayHeaders;
import dev.kostya.ticketplatform.gateway.config.GatewayProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Slf4j
@Component
public class JwtAuthGatewayFilter implements GlobalFilter, Ordered {
    public static final String ATTR_USER_ID = "gateway.auth.userId";
    public static final String ATTR_USER_ROLE = "gateway.auth.userRole";

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String STAFF_ACCESS_KEY_PREFIX = "auth:access:";

    private static final Pattern PUBLIC_EVENT_BY_ID = Pattern.compile("^/events/\\d+$");
    private static final Pattern PUBLIC_SESSIONS_BY_EVENT = Pattern.compile("^/event/sessions/\\d+$");

    private final GatewayProperties properties;
    private final ReactiveStringRedisTemplate redisTemplate;
    private final GatewayErrorWriter errorWriter;
    private final SecretKey accessKey;

    public JwtAuthGatewayFilter(
            GatewayProperties properties,
            ReactiveStringRedisTemplate redisTemplate,
            GatewayErrorWriter errorWriter
    ) {
        this.properties = properties;
        this.redisTemplate = redisTemplate;
        this.errorWriter = errorWriter;
        byte[] keyBytes = Decoders.BASE64.decode(properties.getSecurity().getJwtAccessSecret());
        this.accessKey = Keys.hmacShaKeyFor(keyBytes);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest sanitizedRequest = stripSensitiveHeaders(exchange.getRequest());
        ServerWebExchange sanitizedExchange = exchange.mutate().request(sanitizedRequest).build();
        boolean publicRoute = isPublicRoute(sanitizedRequest);

        String token = extractToken(sanitizedRequest);
        if (token == null) {
            return handleUnauthenticated(sanitizedExchange, chain, publicRoute);
        }

        Optional<ParsedToken> parsedOpt = parseAccessToken(token);
        if (parsedOpt.isEmpty()) {
            return handleUnauthenticated(sanitizedExchange, chain, publicRoute);
        }

        ParsedToken parsed = parsedOpt.get();
        if (parsed.role() == Role.ROLE_CLIENT) {
            return forwardAuthenticated(sanitizedExchange, chain, parsed, "");
        }

        return resolveStaffAccessFromRedis(parsed.userId())
                .flatMap(entries -> {
                    if (!isStaffSnapshotValid(entries, parsed.role())) {
                        return handleUnauthenticated(sanitizedExchange, chain, publicRoute);
                    }
                    String scopes = entries.getOrDefault("scopes", "");
                    return forwardAuthenticated(sanitizedExchange, chain, parsed, scopes);
                })
                .onErrorResume(ex -> {
                    log.error("Failed to read staff access from Redis for user {}: {}",
                            parsed.userId(), ex.getMessage(), ex);
                    return handleUnauthenticated(sanitizedExchange, chain, publicRoute);
                });
    }

    private ServerHttpRequest stripSensitiveHeaders(ServerHttpRequest request) {
        return request.mutate()
                .headers(headers -> GatewayHeaders.SENSITIVE_HEADERS.forEach(headers::remove))
                .build();
    }

    private Mono<Map<String, String>> resolveStaffAccessFromRedis(Long userId) {
        return redisTemplate.<String, String>opsForHash()
                .entries(STAFF_ACCESS_KEY_PREFIX + userId)
                .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    private boolean isStaffSnapshotValid(Map<String, String> entries, Role expectedRole) {
        if (entries == null || entries.isEmpty()) {
            return false;
        }
        boolean active = Boolean.parseBoolean(entries.get("active"));
        String cachedRole = entries.get("role");
        return active && expectedRole.name().equals(cachedRole);
    }

    private Mono<Void> forwardAuthenticated(
            ServerWebExchange exchange,
            GatewayFilterChain chain,
            ParsedToken token,
            String encodedScopes
    ) {
        ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .header(GatewayHeaders.INTERNAL_SECRET, properties.getSecurity().getInternalSecret())
                .header(GatewayHeaders.USER_ID, String.valueOf(token.userId()))
                .header(GatewayHeaders.USER_ROLE, token.role().name())
                .header(GatewayHeaders.USER_SCOPES, encodedScopes)
                .header(GatewayHeaders.SESSION_ID, token.sessionId().toString())
                .build();

        exchange.getAttributes().put(ATTR_USER_ID, token.userId());
        exchange.getAttributes().put(ATTR_USER_ROLE, token.role());

        return chain.filter(exchange.mutate().request(mutatedRequest).build());
    }

    private Mono<Void> handleUnauthenticated(
            ServerWebExchange exchange,
            GatewayFilterChain chain,
            boolean publicRoute
    ) {
        if (publicRoute) {
            return chain.filter(exchange);
        }
        return errorWriter.writeError(exchange, HttpStatus.UNAUTHORIZED, "Authentication required");
    }

    private String extractToken(ServerHttpRequest request) {
        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            return authHeader.substring(BEARER_PREFIX.length()).trim();
        }
        HttpCookie cookie = request.getCookies()
                .getFirst(properties.getSecurity().getAccessCookieName());
        return cookie != null ? cookie.getValue() : null;
    }

    private Optional<ParsedToken> parseAccessToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(accessKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String subject = claims.getSubject();
            String roleClaim = claims.get("role", String.class);
            String sessionClaim = claims.get("session", String.class);
            if (subject == null || roleClaim == null || sessionClaim == null) {
                return Optional.empty();
            }
            Long userId = Long.valueOf(subject);
            Role role = Role.valueOf(roleClaim);
            UUID sessionId = UUID.fromString(sessionClaim);
            return Optional.of(new ParsedToken(userId, role, sessionId));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private boolean isPublicRoute(ServerHttpRequest request) {
        String path = request.getPath().value();
        if (path.startsWith("/auth/")) {
            return true;
        }
        if (request.getMethod() != HttpMethod.GET) {
            return false;
        }
        return path.equals("/events/catalog")
                || path.equals("/events/list")
                || path.equals("/cities/list")
                || path.equals("/swagger-ui.html")
                || path.startsWith("/webjars/")
                || PUBLIC_EVENT_BY_ID.matcher(path).matches()
                || PUBLIC_SESSIONS_BY_EVENT.matcher(path).matches()
                || path.startsWith("/event/sessions/available-days/")
                || path.startsWith("/swagger-ui/")
                || path.startsWith("/v3/api-docs");
    }

    private record ParsedToken(Long userId, Role role, UUID sessionId) { }
}
