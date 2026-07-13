if redis.call('EXISTS', KEYS[1]) == 1 then
    return 1
end

local hourly = redis.call('INCR', KEYS[2])
if hourly == 1 then
    redis.call('EXPIRE', KEYS[2], 3600)
end
if hourly > 10 then
    return 2
end

local perIp = redis.call('INCR', KEYS[3])
if perIp == 1 then
    redis.call('EXPIRE', KEYS[3], 60)
end
if perIp > 20 then
    return 3
end

redis.call('SET', KEYS[1], '1', 'EX', 60)
return 0
