package dev.kostya.ticketplatform.order.repositories;

import dev.kostya.ticketplatform.order.config.HoldProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import java.util.*;

@Log4j2
@Repository
@RequiredArgsConstructor
public class RedisSeatHoldRepository implements SeatHoldRepository {

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> HOLD_SCRIPT = new DefaultRedisScript<>("""
            local userKey = KEYS[1]
            local userId = ARGV[1]
            local ttl = tonumber(ARGV[2])
            local maxSeats = tonumber(ARGV[3])
            local ticketPrefix = ARGV[4]
            local reqCount = #KEYS - 1
            
            local existing = redis.call('SMEMBERS', userKey)
            local active = {}
            local activeMap = {}
            for _, id in ipairs(existing) do
                if redis.call('GET', ticketPrefix .. id) == userId then
                    table.insert(active, id)
                    activeMap[id] = true
                else
                    redis.call('SREM', userKey, id)
                end
            end
            
            local effectiveTtl = ttl
            if #active > 0 then
                local currentTtl = redis.call('TTL', ticketPrefix .. active[1])
                if currentTtl <= 0 then
                    active = {}
                    activeMap = {}
                else
                    effectiveTtl = currentTtl
                end
            end
            
            local newIds = {}
            for i = 1, reqCount do
                local tKey = KEYS[1 + i]
                local tId = ARGV[4 + i]
                local owner = redis.call('GET', tKey)
                if owner and owner ~= userId then
                    return {'CONFLICT', tId}
                end
                if not activeMap[tId] then
                    activeMap[tId] = true
                    table.insert(newIds, tId)
                end
            end
            
            if (#active + #newIds) > maxSeats then
                return {'LIMIT_EXCEEDED', tostring(maxSeats)}
            end
            
            for i = 1, reqCount do
                local tKey = KEYS[1 + i]
                local tId = ARGV[4 + i]
                redis.call('SET', tKey, userId, 'EX', effectiveTtl)
                redis.call('SADD', userKey, tId)
            end
            
            redis.call('EXPIRE', userKey, effectiveTtl + 10)
            
            local result = {'OK', tostring(effectiveTtl)}
            
            for _, id in ipairs(active) do
                table.insert(result, id)
            end
            for _, id in ipairs(newIds) do
                table.insert(result, id)
            end
            return result
            """, List.class);

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> RELEASE_SCRIPT = new DefaultRedisScript<>("""
            local userKey = KEYS[1]
            local userId = ARGV[1]
            local ticketPrefix = ARGV[2]
            local reqCount = #KEYS - 1
            
            for i = 1, reqCount do
                local tKey = KEYS[1 + i]
                local tId = ARGV[2 + i]
                if redis.call('GET', tKey) == userId then
                    redis.call('DEL', tKey)
                    redis.call('SREM', userKey, tId)
                end
            end
            
            local remaining = redis.call('SMEMBERS', userKey)
            if #remaining == 0 then
                return {'0'}
            end
           
            local result = {'0'}
            
            for _, id in ipairs(remaining) do
                if redis.call('GET', ticketPrefix .. id) == userId then
                    table.insert(result, id)
                else
                    redis.call('SREM', userKey, id)
                end
            end
            
            if #result == 1 then
                redis.call('DEL', userKey)
                return {'0'}
            end
            
            local ttl = redis.call('TTL', ticketPrefix .. result[2])
            if ttl <= 0 then
                redis.call('DEL', userKey)
                return {'0'}
            end
            
            result[1] = tostring(ttl)
            return result
            """, List.class);

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> GET_USER_HOLDS_SCRIPT = new DefaultRedisScript<>("""
            local userKey = KEYS[1]
            local userId = ARGV[1]
            local ticketPrefix = ARGV[2]
            
            local existing = redis.call('SMEMBERS', userKey)
            if #existing == 0 then
                return {'0'}
            end
            
            local result = {'0'}
            
            for _, id in ipairs(existing) do
                if redis.call('GET', ticketPrefix .. id) == userId then
                    table.insert(result, id)
                else
                    redis.call('SREM', userKey, id)
                end
            end
            
            if #result == 1 then
                redis.call('DEL', userKey)
                return {'0'}
            end
            
            local ttl = redis.call('TTL', ticketPrefix .. result[2])
            if ttl <= 0 then
                redis.call('DEL', userKey)
                return {'0'}
            end
            
            result[1] = tostring(ttl)
            return result
            """, List.class);

    private static final DefaultRedisScript<String> VERIFY_OWNERSHIP_SCRIPT = new DefaultRedisScript<>("""
            local userId = ARGV[1]
            
            for i = 1, #KEYS do
                if redis.call('GET', KEYS[i]) ~= userId then
                    return ARGV[1 + i]
                end
            end
            return 'OK'
            """, String.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public HoldOperationResult holdTickets(
            Long sessionId,
            Long userId,
            Collection<Long> ticketIds,
            HoldProperties.Policy properties
    ) {
        if (ticketIds == null || ticketIds.isEmpty()) {
            throw new IllegalArgumentException("ticketIds must not be empty");
        }

        List<Long> uniqueIds = deduplicate( ticketIds );

        List<String> keys = new ArrayList<>( 1 + uniqueIds.size() );
        keys.add( userSetKey( sessionId, userId ) );
        uniqueIds.forEach( id -> keys.add( ticketKey( sessionId, id ) ) );

        List<String> args = new ArrayList<>( 4 + uniqueIds.size() );
        args.add( userId.toString() );
        args.add( String.valueOf( properties.getTtlSeconds() ) );
        args.add( String.valueOf( properties.getMaxSeats() ) );
        args.add( ticketKeyPrefix( sessionId ) );
        uniqueIds.forEach( id -> args.add( id.toString() ) );

        List<?> raw = redisTemplate.execute( HOLD_SCRIPT, keys, args.toArray() );
        if (raw == null || raw.size() < 2) {
            throw new IllegalStateException("Unexpected null response from Redis hold script");
        }

        String code = String.valueOf( raw.get(0) );
        String detail = String.valueOf( raw.get(1) );

        return switch (code) {
            case "OK" -> HoldOperationResult.ok(
                    Long.parseLong( detail ),
                    parseSortedIds( raw, 2 )
            );
            case "CONFLICT" -> HoldOperationResult.conflict( Long.parseLong( detail ) );
            case "LIMIT_EXCEEDED" -> HoldOperationResult.limitExceeded( Integer.parseInt( detail ) );
            default -> throw new IllegalStateException("Unknown hold script result: " + code);
        };
    }

    @Override
    public UserHoldState releaseTickets(Long sessionId, Long userId, Collection<Long> ticketIds) {
        if (ticketIds == null || ticketIds.isEmpty()) {
            return findUserHolds( sessionId, userId );
        }

        List<Long> uniqueIds = deduplicate( ticketIds );

        List<String> keys = new ArrayList<>( 1 + uniqueIds.size() );
        keys.add( userSetKey( sessionId, userId ) );
        uniqueIds.forEach( id -> keys.add( ticketKey( sessionId, id ) ) );

        List<String> args = new ArrayList<>( 2 + uniqueIds.size() );
        args.add( userId.toString() );
        args.add( ticketKeyPrefix( sessionId ) );
        uniqueIds.forEach( id -> args.add( id.toString() ) );

        List<?> raw = redisTemplate.execute( RELEASE_SCRIPT, keys, args.toArray() );
        return parseUserHoldState( raw );
    }

    @Override
    public UserHoldState findUserHolds(Long sessionId, Long userId) {
        List<?> raw = redisTemplate.execute(
                GET_USER_HOLDS_SCRIPT,
                List.of( userSetKey( sessionId, userId ) ),
                userId.toString(),
                ticketKeyPrefix( sessionId )
        );

        return parseUserHoldState( raw );
    }

    @Override
    public Optional<Long> findFirstNotOwnedByUser(Long sessionId, Long userId, Collection<Long> ticketIds) {
        if (ticketIds == null || ticketIds.isEmpty()) {
            return Optional.empty();
        }

        List<Long> uniqueIds = deduplicate( ticketIds );

        List<String> keys = uniqueIds.stream()
                .map( id -> ticketKey( sessionId, id ) )
                .toList();

        List<String> args = new ArrayList<>( 1 + uniqueIds.size() );
        args.add( userId.toString() );
        uniqueIds.forEach( id -> args.add( id.toString() ) );

        String result = redisTemplate.execute(VERIFY_OWNERSHIP_SCRIPT, keys, args.toArray() );
        if (result == null) {
            throw new IllegalStateException("Unexpected null response from Redis ownership verification script");
        }
        if ("OK".equals( result )) {
            return Optional.empty();
        }

        return Optional.of( Long.parseLong( result ) );
    }

    @Override
    public Map<Long, Long> findHoldOwners(Long sessionId, Collection<Long> ticketIds) {
        if (ticketIds == null || ticketIds.isEmpty()) {
            return Map.of();
        }

        List<Long> uniqueIds = deduplicate( ticketIds );

        List<String> keys = uniqueIds.stream()
                .map( id -> ticketKey( sessionId, id ) )
                .toList();

        List<String> values = redisTemplate.opsForValue().multiGet( keys );
        if (values == null) {
            return Map.of();
        }

        Map<Long, Long> owners = new HashMap<>();
        int limit = Math.min( uniqueIds.size(), values.size() );
        for (int i = 0; i < limit; i++) {
            String owner = values.get(i);
            if (owner != null) {
                owners.put( uniqueIds.get(i), Long.parseLong( owner ) );
            }
        }

        return owners;
    }

    private UserHoldState parseUserHoldState(List<?> raw) {
        if (raw == null || raw.isEmpty()) {
            return UserHoldState.empty();
        }

        long ttl = Long.parseLong( String.valueOf( raw.getFirst() ) );
        if (ttl <= 0 || raw.size() == 1) {
            return UserHoldState.empty();
        }

        return new UserHoldState( parseSortedIds( raw, 1 ), ttl );
    }

    private List<Long> parseSortedIds(List<?> raw, int fromIndex) {
        List<Long> ids = new ArrayList<>( raw.size() - fromIndex );
        for (int i = fromIndex; i < raw.size(); i++) {
            ids.add( Long.parseLong( String.valueOf( raw.get(i) ) ) );
        }

        ids.sort( Long::compareTo );

        return ids;
    }

    private List<Long> deduplicate(Collection<Long> ticketIds) {
        if (ticketIds == null || ticketIds.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(new LinkedHashSet<>(ticketIds));
    }

    private String sessionHashTag(Long sessionId) {
        return "hold:{session:" + sessionId + "}:";
    }

    private String ticketKeyPrefix(Long sessionId) {
        return sessionHashTag(sessionId) + "ticket:";
    }

    private String ticketKey(Long sessionId, Long ticketId) {
        return ticketKeyPrefix(sessionId) + ticketId;
    }

    private String userSetKey(Long sessionId, Long userId) {
        return sessionHashTag(sessionId) + "user:" + userId;
    }
}
