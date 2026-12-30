-- KEYS[1]: seckill:reservation:{orderId}
-- KEYS[2]: seckill:reservation:pending
-- ARGV[1]: target status (PENDING | PUBLISHED | SUCCEEDED | FAILED)
-- ARGV[2]: updatedAtMillis
-- ARGV[3]: orderId
-- ARGV[4]: nextScoreMillis (used only when target status is PENDING)
-- Returns: 1 if transitioned, 0 if skipped to protect terminal state

local current = redis.call('HGET', KEYS[1], 'status')
local target = ARGV[1]

if (target == 'PUBLISHED' or target == 'PENDING') and (current == 'SUCCEEDED' or current == 'FAILED') then
    redis.call('ZREM', KEYS[2], ARGV[3])
    return 0
end

redis.call('HSET', KEYS[1], 'status', target, 'updatedAt', ARGV[2])
redis.call('EXPIRE', KEYS[1], 86400)

if target == 'SUCCEEDED' or target == 'FAILED' or target == 'PUBLISHED' then
    redis.call('ZREM', KEYS[2], ARGV[3])
else
    redis.call('ZADD', KEYS[2], tonumber(ARGV[4]), ARGV[3])
end

return 1
