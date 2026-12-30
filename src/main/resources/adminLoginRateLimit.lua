-- KEYS[1] admin account failure counter (15m window)
-- KEYS[2] client IP failure counter (5m window)
-- ARGV[1] mode: "check" or "record"
local mode = ARGV[1]
local accountLimit = 5
local ipLimit = 20

if mode == 'check' then
    local acct = tonumber(redis.call('GET', KEYS[1]) or '0')
    if acct >= accountLimit then
        return 1
    end
    local ip = tonumber(redis.call('GET', KEYS[2]) or '0')
    if ip >= ipLimit then
        return 2
    end
    return 0
end

local acct = redis.call('INCR', KEYS[1])
if acct == 1 then
    redis.call('EXPIRE', KEYS[1], 900)
end
local ip = redis.call('INCR', KEYS[2])
if ip == 1 then
    redis.call('EXPIRE', KEYS[2], 300)
end
if acct >= accountLimit then
    return 1
end
if ip >= ipLimit then
    return 2
end
return 0
