package dev.kostya.ticketplatform.gateway.security;


import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.gateway.config.GatewayProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class QueueTokenGatewayFilter implements GlobalFilter, Ordered {
    public static final String QUEUE_TOKEN_HEADER = "X-Queue-Token";
    private static final String CLAIM_SESSION_ID = "sid";

    private static final Pattern SEAT_MAP_PATH = Pattern.compile("^/tickets/sessions/(\\d+)/seat-map$");
    private static final Pattern HOLDS_PATH = Pattern.compile("^/holds/sessions/(\\d+)$");
    private static final Pattern CHECKOUT_PATH = Pattern.compile("^/orders/sessions/(\\d+)/(?:checkout|cashier/checkout)$");

    private final GatewayProperties properties;
    private final GatewayErrorWriter errorWriter;
    private final SecretKey queueTokenKey;

    public QueueTokenGatewayFilter(
            GatewayProperties properties,
            GatewayErrorWriter errorWriter
    ) {
        this.properties = properties;
        this.errorWriter = errorWriter;
        this.queueTokenKey = Keys.hmacShaKeyFor(
                properties.getWaitingRoom().getTokenSecret().getBytes(StandardCharsets.UTF_8)
        );
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!properties.getWaitingRoom().isEnabled()) {
            return chain.filter(exchange);
        }

        Optional<Long> sessionIdOpt = extractProtectedSessionId(exchange.getRequest());
        if (sessionIdOpt.isEmpty()) {
            return chain.filter(exchange);
        }

        Long userId = exchange.getAttribute(JwtAuthGatewayFilter.ATTR_USER_ID);
        if (userId == null) {
            return errorWriter.writeError(exchange, HttpStatus.UNAUTHORIZED, "Authentication required");
        }

        Role userRole = exchange.getAttribute(JwtAuthGatewayFilter.ATTR_USER_ROLE);
        if (userRole == Role.ROLE_ADMIN || userRole == Role.ROLE_SERVER) {
            return chain.filter(exchange);
        }

        String queueToken = exchange.getRequest().getHeaders().getFirst(QUEUE_TOKEN_HEADER);
        if (!isValidQueueToken(queueToken, userId, sessionIdOpt.get())) {
            return errorWriter.writeError(
                    exchange,
                    HttpStatus.FORBIDDEN,
                    "Valid X-Queue-Token header is required for this session"
            );
        }

        return chain.filter(exchange);
    }

    private Optional<Long> extractProtectedSessionId(ServerHttpRequest request) {
        String path = request.getPath().value();
        HttpMethod method = request.getMethod();
        if (HttpMethod.GET.equals(method)) {
            return matchSessionId(SEAT_MAP_PATH, path);
        }
        if (HttpMethod.POST.equals(method)) {
            return matchSessionId(HOLDS_PATH, path)
                    .or(() -> matchSessionId(CHECKOUT_PATH, path));
        }
        return Optional.empty();
    }

    private Optional<Long> matchSessionId(Pattern pattern, String path) {
        Matcher matcher = pattern.matcher(path);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.valueOf(matcher.group(1)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private boolean isValidQueueToken(String token, Long expectedUserId, Long expectedSessionId) {
        if (token == null || token.isBlank()) {
            return false;
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(queueTokenKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String subject = claims.getSubject();
            Number sessionIdClaims = claims.get(CLAIM_SESSION_ID, Number.class);
            return String.valueOf(expectedUserId).equals(subject)
                    && sessionIdClaims != null
                    && expectedSessionId.equals(sessionIdClaims.longValue());
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }
}
