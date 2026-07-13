local voucherId = ARGV[1]
local userId = ARGV[2]
local orderId = ARGV[3]
local now = ARGV[4]
local stockKey = 'seckill:stock:' .. voucherId
local orderKey = 'seckill:order-map:' .. voucherId
local reservationKey = 'seckill:reservation:' .. orderId
local pendingKey = 'seckill:reservation:pending'

local status = redis.call('hget', reservationKey, 'status')
if status == 'SUCCEEDED' or status == 'FAILED' then
    return 0
end

if redis.call('hget', orderKey, userId) == orderId then
    redis.call('hdel', orderKey, userId)
    redis.call('incrby', stockKey, 1)
end
redis.call('hset', reservationKey, 'status', 'FAILED', 'updatedAt', now)
redis.call('expire', reservationKey, 86400)
redis.call('zrem', pendingKey, orderId)
return 1
