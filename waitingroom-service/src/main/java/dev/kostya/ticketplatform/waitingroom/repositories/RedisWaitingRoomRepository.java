package dev.kostya.ticketplatform.waitingroom.repositories;

import dev.kostya.ticketplatform.waitingroom.enums.QueueType;
import dev.kostya.ticketplatform.waitingroom.enums.WaitingRoomStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class RedisWaitingRoomRepository implements WaitingRoomRepository {
    private static final String ACTIVE_SESSIONS_KEY = "wr:active-sessions";
    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> joinOrAdmitScript = new DefaultRedisScript<>();
    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> promoteBatchScript = new DefaultRedisScript<>();

    static {
        joinOrAdmitScript.setLocation(
                new ClassPathResource("redis/waitingroom/joinOrAdmit.lua")
        );
        joinOrAdmitScript.setResultType(List.class);

        promoteBatchScript.setLocation(
                new ClassPathResource("redis/waitingroom/promoteBatch.lua")
        );
        promoteBatchScript.setResultType(List.class);
    }

    private final StringRedisTemplate redisTemplate;

    @Override
    public JoinResult joinOrAdmit(
            Long sessionId,
            Long userId,
            QueueType queueType,
            int maxActive,
            long admissionTtlMs,
            long nowMs
    ) {
        String activeKey = activeKey( sessionId );
        String targetQueueKey = queueKey( sessionId, queueType );
        String otherQueueKey = queueKey(
                sessionId,
                queueType == QueueType.CASHIER
                        ? QueueType.CLIENT
                        : QueueType.CASHIER
        );
        long expiresAtMs = nowMs + admissionTtlMs;

        List<?> result = redisTemplate.execute(
                joinOrAdmitScript,
                List.of( activeKey, targetQueueKey, otherQueueKey ),
                String.valueOf( userId ),
                String.valueOf( nowMs ),
                String.valueOf( expiresAtMs ),
                String.valueOf( maxActive )
        );

        if (result == null || result.size() < 4) {
            throw new IllegalStateException("Unexpected result from joinOrAdmit.lua for session " + sessionId);
        }

        boolean admitted = toLong( result.get(0) ) == 1L;
        long resultExpiresAt = toLong( result.get(1) );
        long position = toLong( result.get(2) );
        long queueSize = toLong( result.get(3) );

        if (!admitted) {
            redisTemplate.opsForSet().add(
                    ACTIVE_SESSIONS_KEY,
                    String.valueOf( sessionId )
            );
        }

        return new JoinResult(
                admitted,
                resultExpiresAt,
                position,
                queueSize
        );
    }

    @Override
    public int promoteBatch(
            Long sessionId,
            int maxActive,
            int cashierQuotaPercent,
            long admissionTtlMs,
            long nowMs
    ) {
        long expiresAtMs = nowMs + admissionTtlMs;

        List<?> result = redisTemplate.execute(
                promoteBatchScript,
                List.of(
                        activeKey(sessionId),
                        queueKey(sessionId, QueueType.CASHIER),
                        queueKey(sessionId, QueueType.CLIENT)
                ),
                String.valueOf( nowMs ),
                String.valueOf( expiresAtMs ),
                String.valueOf( maxActive ),
                String.valueOf( cashierQuotaPercent )
        );

        if (result == null || result.size() < 2) {
            return 0;
        }

        int promotedCount = (int) toLong( result.get(0) );
        long remainingTotalQueueSize = toLong( result.get(1) );

        if (remainingTotalQueueSize == 0L) {
            redisTemplate.opsForSet().remove(
                    ACTIVE_SESSIONS_KEY,
                    String.valueOf( sessionId)
            );
        }

        return promotedCount;
    }

    @Override
    public UserRoomState getStatus(Long sessionId, Long userId, QueueType queueType, long nowMs) {
        String member = String.valueOf(userId);

        Double activeScore = redisTemplate.opsForZSet().score(activeKey(sessionId), member);
        if (activeScore != null && activeScore.longValue() > nowMs) {
            return new UserRoomState(WaitingRoomStatus.ADMITTED, null, null, activeScore.longValue());
        }

        String queueKey = queueKey(sessionId, queueType);
        Long rank = redisTemplate.opsForZSet().rank(queueKey, member);
        if (rank != null) {
            Long size = redisTemplate.opsForZSet().zCard(queueKey);
            return new UserRoomState(WaitingRoomStatus.QUEUED, rank + 1, size != null ? size : rank + 1, null);
        }

        return new UserRoomState(WaitingRoomStatus.NOT_IN_ROOM, null, null, null);
    }

    @Override
    public void leave(Long sessionId, Long userId) {
        String member = String.valueOf(userId);
        redisTemplate.opsForZSet().remove(activeKey(sessionId), member);
        redisTemplate.opsForZSet().remove(queueKey(sessionId, QueueType.CLIENT), member);
        redisTemplate.opsForZSet().remove(queueKey(sessionId, QueueType.CASHIER), member);
    }

    @Override
    public void releaseActiveSlot(Long sessionId, Long userId) {
        redisTemplate.opsForZSet().remove(activeKey(sessionId), String.valueOf(userId));
    }

    // Возвращает все sessionId, для которых сейчас есть ожидающие пользователи
    @Override
    public Set<Long> getActiveSessionIds() {
        Set<String> members = redisTemplate.opsForSet().members(ACTIVE_SESSIONS_KEY);
        if (members == null || members.isEmpty()) {
            return Collections.emptySet();
        }
        return members.stream()
                .map(Long::valueOf)
                .collect(Collectors.toSet());
    }

    @Override
    public void closeSession(Long sessionId) {
        redisTemplate.delete(List.of(
                activeKey( sessionId ),
                queueKey(sessionId, QueueType.CLIENT),
                queueKey(sessionId, QueueType.CASHIER)
        ));
        redisTemplate.opsForSet().remove(
                ACTIVE_SESSIONS_KEY,
                String.valueOf(sessionId)
        );
    }

    private String activeKey(Long sessionId) {
        return "wr:{session:" + sessionId + "}:active";
    }

    private String queueKey(Long sessionId, QueueType queueType) {
        String suffix = queueType == QueueType.CASHIER ? "cashier" : "client";
        return "wr:{session:" + sessionId + "}:queue:" + suffix;
    }

    private long toLong(Object value) {
        return ((Number) value).longValue();
    }
}
