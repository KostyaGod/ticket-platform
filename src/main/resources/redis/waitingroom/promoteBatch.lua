-- KEYS[1]: wr:{session:<id>}:active
-- KEYS[2]: wr:{session:<id>}:queue:cashier
-- KEYS[3]: wr:{session:<id>}:queue:client
-- ARGV[1]: nowMs
-- ARGV[2]: expiresAtMs
-- ARGV[3]: maxActive
-- ARGV[4]: cashierQuotaPercent
-- Возвращает: {promotedCount, remainingTotalQueueSize}

local activeKey = KEYS[1]
local cashierQueueKey = KEYS[2]
local clientQueueKey = KEYS[3]

local nowMs = tonumber(ARGV[1])
local expiresAt = tonumber(ARGV[2])
local maxActive = tonumber(ARGV[3])
local cashierQuotaPercent = tonumber(ARGV[4])

-- 1. Чистим протухших и считаем свободные слоты
redis.call('ZREMRANGEBYSCORE', activeKey, '-inf', nowMs)
local freeSlots = maxActive - redis.call('ZCARD', activeKey)

if freeSlots <= 0 then
    local totalLeft = redis.call('ZCARD', cashierQueueKey) + redis.call('ZCARD', clientQueueKey)
    return {0, totalLeft}
end

-- Вспомогательная функция: забирает до count человек из queueKey и переносит в activeKey
local function promoteFrom(queueKey, count)
    if count <= 0 then
        return 0
    end
    local pooped = redis.call('ZPOPMIN', queueKey, count)
    local moved = 0
    for i = 1, #pooped, 2 do
        redis.call('ZADD', activeKey, expiresAt, pooped[i])
        moved = moved + 1
    end
    return moved
end

local cashierQuota = math.ceil(freeSlots * cashierQuotaPercent / 100)
local promotedCashiers = promoteFrom(cashierQueueKey, cashierQuota)
local remaining = freeSlots - promotedCashiers

local promotedClients = promoteFrom(clientQueueKey, remaining)
remaining = remaining - promotedClients

local extraCashiers = promoteFrom(cashierQueueKey, remaining)
local totalPromoted = promotedClients + promotedCashiers + extraCashiers

local totalLeft = redis.call('ZCARD', cashierQueueKey) + redis.call('ZCARD', clientQueueKey)
return {totalPromoted, totalLeft}