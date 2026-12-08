package dev.kostya.ticketplatform.waitingroom.repositories;

import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Slf4j
@Repository
@RequiredArgsConstructor
public class RedisWaitingRoomSessionCache implements WaitingRoomSessionCache {
    private static final Duration FOUND_TTL = Duration.ofMinutes(5);
    private static final Duration NOT_FOUND_TTL = Duration.ofSeconds(30);
    private static final String FIELD_FOUND = "found";
    private static final String FIELD_ORG_ID = "organizationId";
    private static final String FIELD_VENUE_ID = "venueId";
    private static final String FIELD_SCHEDULED = "scheduled";
    private static final String FIELD_SALES_START = "salesStartAt";
    private static final String FIELD_SALES_END = "salesEndAt";
    private static final String FIELD_SYNCED_AT = "syncedAt";
    private static final DefaultRedisScript<Long> UPDATE_IF_PRESENT_SCRIPT = new DefaultRedisScript<>();

    static {
        UPDATE_IF_PRESENT_SCRIPT.setLocation(
                new ClassPathResource("redis/waitingroom/updateIfPresent.lua")
        );
        UPDATE_IF_PRESENT_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redisTemplate;

    @Override
    public CacheLookupResult findBySessionId(Long sessionId) {
        Map<Object, Object> entries = redisTemplate.opsForHash()
                .entries( metaKey(sessionId) );
        if  (entries.isEmpty()) {
            return new CacheLookupResult.Miss();
        }

        String found = (String) entries.get( FIELD_FOUND );
        if ("false".equals(found)) {
            return new CacheLookupResult.NotFound();
        }
        if (!"true".equals(found)) {
            return new CacheLookupResult.Miss();
        }

        try {
            WaitingRoomSessionInfo info = new WaitingRoomSessionInfo(
                    sessionId,
                    parseLong( entries.get(FIELD_ORG_ID) ),
                    parseLong( entries.get(FIELD_VENUE_ID) ),
                    Boolean.parseBoolean( (String) entries.get(FIELD_SCHEDULED) ),
                    Instant.ofEpochMilli( parseLong( entries.get(FIELD_SALES_START) ) ),
                    Instant.ofEpochMilli( parseLong( entries.get(FIELD_SALES_END) ) ),
                    Instant.ofEpochMilli( parseLong( entries.get(FIELD_SYNCED_AT) ) )
            );
            return new CacheLookupResult.Found( info );
        } catch (RuntimeException ex) {
            log.warn("Corrupted waiting room session cache entry for session {}, treating as miss",
                    sessionId, ex);
            return new CacheLookupResult.Miss();
        }
    }

    @Override
    public void saveFound(WaitingRoomSessionInfo info) {
        String key = metaKey( info.sessionId() );
        Instant syncedAt = info.syncedAt() != null
                ? info.syncedAt()
                : Instant.EPOCH;
        Map<String, Object> data = Map.of(
                FIELD_FOUND, "true",
                FIELD_ORG_ID, String.valueOf(info.organizationId()),
                FIELD_VENUE_ID, String.valueOf(info.venueId()),
                FIELD_SCHEDULED, String.valueOf(info.scheduled()),
                FIELD_SALES_START, String.valueOf(info.salesStartAt().toEpochMilli()),
                FIELD_SALES_END, String.valueOf(info.salesEndAt().toEpochMilli()),
                FIELD_SYNCED_AT, String.valueOf(syncedAt.toEpochMilli())
        );
        redisTemplate.opsForHash().putAll( key, data );
        redisTemplate.expire( key, FOUND_TTL );
    }

    @Override
    public void saveNotFound(Long sessionId) {
        String key = metaKey( sessionId );
        redisTemplate.opsForHash().put( key, FIELD_FOUND, "false" );
        redisTemplate.expire( key, NOT_FOUND_TTL );
    }

    @Override
    public boolean updateIfPresent(WaitingRoomSessionInfo info) {
        Instant syncedAt = info.syncedAt() != null
                ? info.syncedAt()
                : Instant.now();
        Long result = redisTemplate.execute(
                UPDATE_IF_PRESENT_SCRIPT,
                List.of( metaKey( info.sessionId() ) ),
                String.valueOf(info.organizationId()),
                String.valueOf(info.venueId()),
                String.valueOf(info.scheduled()),
                String.valueOf(info.salesStartAt().toEpochMilli()),
                String.valueOf(info.salesEndAt().toEpochMilli()),
                String.valueOf(syncedAt.toEpochMilli()),
                String.valueOf(FOUND_TTL.toSeconds())
        );

        return result == null || result >= 0L;
    }

    private Long parseLong(Object value) {
        return Long.parseLong( (String) value );
    }

    private String metaKey(Long sessionId) {
        return "wr:{session:" + sessionId + "}:meta";
    }
}
