package dev.kostya.ticketplatform.auth.repositories;

import dev.kostya.ticketplatform.auth.dto.response.SessionResponse;
import dev.kostya.ticketplatform.auth.exception.SessionNotFoundException;
import dev.kostya.ticketplatform.auth.security.Session;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Репозиторий для управления пользовательскими сессиями в хранилище Redis.
 * <p>
 * Архитектура хранения сессий использует две взаимосвязанные структуры данных:
 * <ul>
 *   <li><b>Redis Hash (ключ "session:{sessionId}"):</b> Хранит детальные атрибуты конкретной сессии:
 *       ID пользователя ({@code userId}), текущий JWT ID ({@code jti}), время создания ({@code createdAt})
 *       и время истечения ({@code expiresAt}). Для данного ключа устанавливается TTL, равный сроку жизни Refresh токена.</li>
 *   <li><b>Redis Set (ключ "user:{userId}"):</b> Содержит множество всех активных {@code sessionId} для конкретного пользователя.
 *       Позволяет быстро находить все сессии пользователя (например, для личного кабинета или сброса всех сессий при смене пароля).</li>
 * </ul>
 * <p>
 * Для исключения проблемы N+1 сетевых запросов при получении списка сессий используется <b>Redis Pipelining</b>,
 * а также реализован механизм <i>ленивой сборки мусора (Lazy Garbage Collection)</i> для очистки ключей из Set,
 * если соответствующий Hash сессии уже удалился по TTL.
 */
@Log4j2
@Repository
@RequiredArgsConstructor
public class RedisSessionRepository implements SessionRepository {
    private final StringRedisTemplate redisTemplate;

    private static final String SESSION_KEY_PREFIX = "session:";
    private static final String USER_KEY_PREFIX = "user:";

    private static final String USER_ID_FIELD = "userId";
    private static final String JTI_FIELD = "jti";
    private static final String CREATED_AT_FIELD = "createdAt";
    private static final String EXPIRES_AT_FIELD = "expiresAt";

    private static final long USER_KEY_TTL_BUFFER_MS = Duration.ofMinutes(4).toMillis();

    private static final DefaultRedisScript<Long> ROTATE_JTI_SCRIPT = createRotateJtiScript();

    private static DefaultRedisScript<Long> createRotateJtiScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText("""
                if redis.call('EXISTS', KEYS[1]) == 0 then
                    return 0
                end
                local currentJti = redis.call('HGET', KEYS[1], 'jti')
                if currentJti ~= ARGV[1] then
                    return 0
                end
                redis.call('HSET', KEYS[1], 'jti', ARGV[2], 'expiresAt', ARGV[3])
                redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[4]))
                local userId = redis.call('HGET', KEYS[1], 'userId')
                if userId then
                    local userKey = ARGV[5] .. userId
                    local userTtl = redis.call('PTTL', userKey)
                    local desiredUserTtl = tonumber(ARGV[4]) + tonumber(ARGV[6])
                    if userTtl < desiredUserTtl then
                        redis.call('PEXPIRE', userKey, desiredUserTtl)
                    end
                end
                return 1
                """);
        script.setResultType(Long.class);
        return script;
    }

    /**
     * Сохраняет новую сессию в Redis.
     * <p>
     * 1. Сохраняет параметры сессии в Hash с ключом "session:{sessionId}".<br>
     * 2. Выставляет TTL ключа Hash на оставшееся время жизни сессии.<br>
     * 3. Добавляет {@code sessionId} в Set "user:{userId}" для отслеживания сессий пользователя.
     *
     * @param session доменный объект сессии
     */
    @Override
    public void save(Session session) {
        String sessionKey = sessionKey(session.getSessionId());

        Map<String, String> data = Map.of(
                USER_ID_FIELD, session.getUserId().toString(),
                JTI_FIELD, session.getJti().toString(),
                CREATED_AT_FIELD, String.valueOf(session.getCreatedAt()),
                EXPIRES_AT_FIELD, String.valueOf(session.getExpiresAt())
        );

        long ttlMs = Math.max(1L, session.getExpiresAt() - System.currentTimeMillis());
        String userKey = userKey(session.getUserId());

        redisTemplate.opsForHash().putAll(sessionKey, data);
        redisTemplate.expire(sessionKey, Duration.ofMillis(ttlMs));
        redisTemplate.opsForSet().add(
                userKey,
                session.getSessionId().toString()
        );
        extendUserKeyTtlIfNeeded(userKey, ttlMs + USER_KEY_TTL_BUFFER_MS);
    }

    /**
     * Атомарно проверяет текущий JTI сессии и обновляет его на новый при ротации Refresh токена,
     * одновременно продлевая срок жизни сессии и множества сессий пользователя.
     *
     * @param sessionId    идентификатор сессии
     * @param expectedJti  ожидаемый текущий JTI из предъявленного Refresh токена
     * @param newJti       новый сгенерированный JTI
     * @param newExpiresAt новое время истечения сессии (epoch millis)
     * @param ttlMs        новый TTL сессии в миллисекундах
     * @return {@code true}, если сессия существовала, JTI совпал и был обновлен; иначе {@code false}
     */
    @Override
    public boolean rotateJti(
            UUID sessionId,
            UUID expectedJti,
            UUID newJti,
            long newExpiresAt,
            long ttlMs
    ) {
        Long updated = redisTemplate.execute(
                ROTATE_JTI_SCRIPT,
                List.of(sessionKey(sessionId)),
                expectedJti.toString(),
                newJti.toString(),
                String.valueOf(newExpiresAt),
                String.valueOf(ttlMs),
                USER_KEY_PREFIX,
                String.valueOf(USER_KEY_TTL_BUFFER_MS)
        );
        return updated != null && updated == 1L;
    }

    private void extendUserKeyTtlIfNeeded(String userKey, long desiredTtlMs) {
        Long currentTtl = redisTemplate.getExpire(userKey, TimeUnit.MILLISECONDS);
        if (currentTtl == null || currentTtl < desiredTtlMs) {
            redisTemplate.expire(userKey, Duration.ofMillis(desiredTtlMs));
        }
    }

    @Override
    public Optional<Session> findById(UUID sessionId) {
        String key = sessionKey(sessionId);

        Map<Object, Object> data =
                redisTemplate.opsForHash().entries(key);

        if (data.isEmpty()) {
            return Optional.empty();
        }

        Session session = new Session(
                sessionId,
                Long.parseLong((String) data.get(USER_ID_FIELD)),
                UUID.fromString((String) data.get(JTI_FIELD)),
                Long.parseLong((String) data.get(CREATED_AT_FIELD)),
                Long.parseLong((String) data.get(EXPIRES_AT_FIELD))
        );

        return Optional.of(session);
    }

    @Override
    public void delete(UUID sessionId, Long userId) {
        if (!existsBySessionIdAndUserId(sessionId, userId))
            throw new SessionNotFoundException();

        redisTemplate.delete(
                sessionKey(sessionId)
        );

        redisTemplate.opsForSet().remove(
                userKey(userId),
                sessionId.toString()
        );
    }

    @Override
    public void deleteAllByUserId(Long userId) {
        String userKey = userKey(userId);

        Set<String> sessionIds = redisTemplate.opsForSet()
                .members(userKey);

        if (sessionIds == null || sessionIds.isEmpty()) {
            redisTemplate.delete(userKey);
            return;
        }

        List<String> keys = sessionIds.stream()
                .map(this::sessionKey)
                .collect(Collectors.toList());

        keys.add(userKey);

        redisTemplate.delete(keys);
    }

    @Override
    public Set<UUID> findSessionIdsByUserId(Long userId) {
        Set<String> sessionIds = getAndCleanUpSessionsSet(userId);

        return sessionIds.stream()
                .map(UUID::fromString)
                .collect(Collectors.toSet());
    }

    /**
     * Возвращает список всех активных сессий пользователя с отметкой текущей сессии.
     * <p>
     * Для максимальной производительности и исключения проблемы N+1 сетевых запросов:
     * 1. Считывается список {@code sessionId} из Redis Set "user:{userId}".
     * 2. Выполняется <b>Redis Pipeline</b> ({@code executePipelined}): все команды {@code HGETALL} для всех сессий
     *    пакетируются и отправляются в Redis за один сетевой запрос.
     * 3. Если по какому-либо ID хеш сессии вернул пустой результат (сессия истекла по TTL в Redis),
     *    такие протухшие ID удаляются из Set пользователя (пакетная ленивая очистка).
     *
     * @param userId           идентификатор пользователя
     * @param currentSessionId идентификатор текущей активной сессии из контекста запроса
     * @return список DTO сессий с флагом isCurrent
     */
    @Override
    public List<SessionResponse> findAllByUserId(
            Long userId,
            UUID currentSessionId
    ) {
        String userKey = userKey(userId);

        Set<String> sessionIds = redisTemplate.opsForSet()
                .members(userKey);

        if (sessionIds == null || sessionIds.isEmpty()) {
            return List.of();
        }

        List<String> sessionIdList = new ArrayList<>(sessionIds);

        List<Object> results = redisTemplate.executePipelined(
                (RedisCallback<Object>) connection -> {
                    byte[] keySerializer;
                    for (String id : sessionIdList) {
                        keySerializer = redisTemplate.getStringSerializer()
                                .serialize(sessionKey(id));

                        connection.hashCommands().hGetAll(keySerializer);
                    }

                    return null;
                }
        );

        List<String> expiredSessionIds = new ArrayList<>();
        List<SessionResponse> responses = new ArrayList<>();

        for (int i = 0; i < sessionIdList.size(); i++) {
            String id = sessionIdList.get(i);

            @SuppressWarnings("unchecked")
            Map<Object, Object> data = (Map<Object, Object>) results.get(i);

            if (data == null || data.isEmpty()) {
                expiredSessionIds.add(id);
                continue;
            }

            UUID sessionId = UUID.fromString(id);
            responses.add(new SessionResponse(
                    sessionId,
                    Long.parseLong((String) data.get(CREATED_AT_FIELD)),
                    Long.parseLong((String) data.get(EXPIRES_AT_FIELD)),
                    Objects.equals(currentSessionId, sessionId)
            ));
        }

        if (!expiredSessionIds.isEmpty()) {
            redisTemplate.opsForSet().remove(
                    userKey,
                    expiredSessionIds.toArray()
            );
        }

        return responses;
    }

    @Override
    public boolean existsBySessionIdAndUserId(UUID sessionId, Long userId) {
        String savedUserId = (String) redisTemplate.opsForHash().get(
                sessionKey(sessionId),
                USER_ID_FIELD
        );

        return Objects.equals(savedUserId, userId.toString());
    }

    /**
     * Возвращает множество активных {@code sessionId} для пользователя с одновременной
     * валидацией существования ключей в Redis через pipeline и удалением протухших сессий из Set.
     *
     * @param userId идентификатор пользователя
     * @return множество валидных активных {@code sessionId}
     */
    private Set<String> getAndCleanUpSessionsSet(Long userId) {
        String userKey = userKey(userId);

        Set<String> sessionIds = redisTemplate.opsForSet()
                .members(userKey);
        log.info("SessionIds Before getAndCleanUpSessionsSet: {}", sessionIds);

        if (sessionIds == null || sessionIds.isEmpty()) {
            return Set.of();
        }

        List<String> sessionIdList = new ArrayList<>(sessionIds);

        List<Object> results = redisTemplate.executePipelined(
                (RedisCallback<Object>) connection -> {
                    byte[] key;
                    for (String id : sessionIdList) {
                        key = redisTemplate.getStringSerializer()
                                .serialize(sessionKey(id));

                        connection.keyCommands().exists(key);
                    }
                    return null;
                }
        );

        log.info("Result: {}", results);

        List<String> expiredSessionIds = new ArrayList<>();
        Set<String> activeSessionIds = new HashSet<>();

        for (int i  = 0; i < sessionIdList.size(); i++) {
            Boolean exists = (Boolean) results.get(i);
            if (Boolean.FALSE.equals(exists)) {
                expiredSessionIds.add(sessionIdList.get(i));
            } else {
                activeSessionIds.add(sessionIdList.get(i));
            }
        }

        if (!expiredSessionIds.isEmpty()) {
            redisTemplate.opsForSet().remove(
                    userKey,
                    expiredSessionIds.toArray()
            );
        }

        log.info("SessionIds After getAndCleanUpSessionsSet: {}", activeSessionIds);
        return activeSessionIds;
    }

    private String sessionKey(String sessionId) {
        return SESSION_KEY_PREFIX + sessionId;
    }

    private String sessionKey(UUID sessionId) {
        return SESSION_KEY_PREFIX + sessionId;
    }

    private String userKey(Long userId) {
        return USER_KEY_PREFIX + userId;
    }

}
