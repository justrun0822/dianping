-- KEYS[1]: login:code:{phone}
-- KEYS[2]: rate:login:fail:phone:{phone}
-- KEYS[3]: rate:login:fail:ip:{ip}
-- ARGV[1]: submitted verification code
-- Returns: 0 = matched & consumed, 1 = mismatch, 2 = phone locked/OTP invalidated, 3 = IP rate limited

local ipFails = tonumber(redis.call('GET', KEYS[3]) or '0')
if ipFails >= 20 then
    return 3
end

local phoneFails = tonumber(redis.call('GET', KEYS[2]) or '0')
if phoneFails >= 5 then
    return 2
end

local expected = redis.call('GET', KEYS[1])
if expected and expected == ARGV[1] then
    redis.call('DEL', KEYS[1])
    redis.call('DEL', KEYS[2])
    return 0
end

local nextIpFails = redis.call('INCR', KEYS[3])
if nextIpFails == 1 then
    redis.call('EXPIRE', KEYS[3], 300)
end

local fails = redis.call('INCR', KEYS[2])
if fails == 1 then
    redis.call('EXPIRE', KEYS[2], 300)
end
if fails >= 5 then
    redis.call('DEL', KEYS[1])
    return 2
end
if nextIpFails >= 20 then
    return 3
end

return 1
