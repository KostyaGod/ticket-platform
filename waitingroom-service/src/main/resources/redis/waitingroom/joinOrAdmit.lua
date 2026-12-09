-- KEYS[1]: wr:{session:<id>}:active
-- KEYS[2]: wr:{session:<id>}:queue:<target>
-- KEYS[3]: wr:{session:<id>}:queue:<other>
-- ARGV[1]: userId
-- ARGV[2]: nowMs
-- ARGV[3]: expiresAtMs
-- ARGV[4]: maxActive
-- Возвращает: {admitted (1/0), expiresAtMs, position (1-based), queueSize}

local activeKey = KEYS[1]
local targetQueueKey = KEYS[2]
local otherQueueKey = KEYS[3]

local userId = ARGV[1]
local now = tonumber(ARGV[2])
local expiresAt = tonumber(ARGV[3])
local maxActive = tonumber(ARGV[4])

-- 1. Удаляем истёкшие допуски
redis.call('ZREMRANGEBYSCORE', activeKey, '-inf', now)

-- 2. Если пользователь уже в комнате — возвращаем его текущий допуск
local existingExp = redis.call('ZSCORE', activeKey, userId)
if existingExp then
    return {1, tonumber(existingExp), 0, 0}
end

-- 3. Удаляем пользователя из альтернативной очереди на случай смены роли
redis.call('ZREM', otherQueueKey, userId)

-- 4. Если есть свободный слот и обе очереди пусты — пускаем сразу
local activeCount = redis.call('ZCARD', activeKey)
local targetQueueSize = redis.call('ZCARD', targetQueueKey)
local otherQueueSize = redis.call('ZCARD', otherQueueKey)

if activeCount < maxActive and targetQueueSize == 0 and otherQueueSize == 0 then
    redis.call('ZADD', activeKey, expiresAt, userId)
    return {1, expiresAt, 0, 0}
end

-- 5. Иначе ставим в очередь (NX не перезаписывает время входа при повторном join)
local added = redis.call('ZADD', targetQueueKey, 'NX', now, userId)
local rank = redis.call('ZRANK', targetQueueKey, userId)
local newSize = targetQueueSize + added

return {0, 0, rank + 1, newSize}