if redis.call('EXISTS', KEYS[1]) == 1 then
    return 1
end

local perIp = tonumber(redis.call('GET', KEYS[3]) or '0')
if perIp >= 20 then
    return 3
end

local hourly = tonumber(redis.call('GET', KEYS[2]) or '0')
if hourly >= 10 then
    return 2
end

local nextHourly = redis.call('INCR', KEYS[2])
if nextHourly == 1 then
    redis.call('EXPIRE', KEYS[2], 3600)
end

local nextIp = redis.call('INCR', KEYS[3])
if nextIp == 1 then
    redis.call('EXPIRE', KEYS[3], 60)
end

redis.call('SET', KEYS[1], '1', 'EX', 60)
return 0
