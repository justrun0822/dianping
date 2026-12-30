-- 1.参数列表
-- 1.1.优惠券id
local voucherId = ARGV[1]
-- 1.2.用户id
local userId = ARGV[2]
-- 1.3.订单id
local orderId = ARGV[3]
-- 1.4.当前毫秒时间戳
local now = tonumber(ARGV[4])

-- 2.数据key
local stockKey = 'seckill:stock:' .. voucherId
local windowKey = 'seckill:window:' .. voucherId
local orderKey = 'seckill:order-map:' .. voucherId
local reservationKey = 'seckill:reservation:' .. orderId
local pendingKey = 'seckill:reservation:pending'

-- 3.脚本业务
-- 3.1.判断活动时间窗口是否已初始化且处于有效期内
local window = redis.call('hmget', windowKey, 'beginTime', 'endTime')
local beginTime = tonumber(window[1])
local endTime = tonumber(window[2])
if beginTime == nil or endTime == nil then
    return -2
end
if now < beginTime then
    return 3
end
if now > endTime then
    return 4
end

-- 3.2.判断库存是否充足
local stock = tonumber(redis.call('get', stockKey))
if stock == nil then
    return -1
end
if stock <= 0 then
    return 1
end

-- 3.3.判断用户是否已下单
if redis.call('hexists', orderKey, userId) == 1 then
    return 2
end

-- 3.4.扣减库存并写入预占状态
redis.call('incrby', stockKey, -1)
redis.call('hset', orderKey, userId, orderId)
redis.call('hset', reservationKey,
    'orderId', orderId,
    'voucherId', voucherId,
    'userId', userId,
    'status', 'PENDING',
    'publishAttempts', '0',
    'createdAt', ARGV[4],
    'updatedAt', ARGV[4])
redis.call('expire', reservationKey, 86400)
redis.call('zadd', pendingKey, now, orderId)
return 0
