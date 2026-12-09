package dev.kostya.ticketplatform.auth.repositories;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Repository
@RequiredArgsConstructor
public class RedisStaffAccessCache {
    private static final String KEY_PREFIX = "auth:access:";
    private static final Duration ACTIVE_TTL = Duration.ofMinutes(30);
    private static final Duration INACTIVE_TTL = Duration.ofMinutes(15);

    private final StringRedisTemplate redisTemplate;

    public Optional<StaffAccessSnapshot> findByUserId(Long userId) {
        Map<Object, Object> entries = redisTemplate.opsForHash().entries( key(userId) );
        if (entries.isEmpty()) {
            return Optional.empty();
        }

        Object roleObj = entries.get("role");
        Object activeObj = entries.get("active");
        if (!(roleObj instanceof String roleStr) || !(activeObj instanceof String activeStr)) {
            log.warn("Corrupted staff access cache entry for user {}, treating as miss", userId);
            return Optional.empty();
        }

        try {
            Role role = Role.valueOf( roleStr );
            boolean active = Boolean.parseBoolean( activeStr );
            Object scopesObj = entries.get("scopes");
            List<AccessScope> scopes = parseScopes( scopesObj instanceof String s ? s : null );

            return Optional.of(
                    new StaffAccessSnapshot( userId, role, active, scopes )
            );
        } catch (RuntimeException ex) {
            log.warn("Failed to parse staff access cache entry for user {}, treating as miss", userId, ex);
            return Optional.empty();
        }
    }

    public void save(StaffAccessSnapshot snapshot) {
        String key = key( snapshot.userId() );

        String scopes = snapshot.scopes().stream()
                .map( AccessScope::toCompactClaim )
                .collect( Collectors.joining( "," ) );

        Map<String, String> data = Map.of(
                "role", snapshot.role().name(),
                "active", String.valueOf( snapshot.active() ),
                "scopes", scopes
        );

        redisTemplate.opsForHash().putAll( key, data );
        redisTemplate.expire( key, snapshot.active() ? ACTIVE_TTL : INACTIVE_TTL );
    }

    public void evict(Long userId) {
        redisTemplate.delete( key(userId) );
    }

    public void evictAll(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }

        List<String> keys = userIds.stream()
                .map(this::key)
                .toList();

        redisTemplate.delete( keys );
    }

    private String key(Long userId) {
        return KEY_PREFIX + userId;
    }

    private List<AccessScope> parseScopes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream( raw.split(",") )
                .map( AccessScope::fromCompactClaim )
                .toList();
    }
}
