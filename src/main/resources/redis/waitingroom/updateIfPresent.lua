-- KEYS[1]: wr:{session:<sessionId>}:meta
-- ARGV[1]: organizationId
-- ARGV[2]: venueId
-- ARGV[3]: scheduled
-- ARGV[4]: salesStartAt
-- ARGV[5]: salesEndAt
-- ARGV[6]: syncedAt
-- ARGV[7]: expireAt
-- Возвращает: 1 / 0

local sessionKey = KEYS[1]

if redis.call('HGET', sessionKey, 'found') ~= 'true' then
    return 0
end
local currentSyncedAt = tonumber(redis.call('HGET', sessionKey, 'syncedAt') or '0')
local incomingSyncedAt = tonumber(ARGV[6])
if incomingSyncedAt < currentSyncedAt then
    return -1
end

redis.call('HSET', sessionKey,
        'organizationId', ARGV[1],
        'venueId', ARGV[2],
        'scheduled', ARGV[3],
        'salesStartAt', ARGV[4],
        'salesEndAt', ARGV[5],
        'syncedAt', ARGV[6]
)
redis.call('EXPIRE', sessionKey, tonumber(ARGV[7]))
return 1