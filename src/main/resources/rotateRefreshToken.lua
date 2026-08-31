-- KEYS[1] old refresh session key
-- KEYS[2] new refresh session key
-- ARGV[1] expected non-sensitive session value
-- ARGV[2] new TTL in milliseconds
local current = redis.call('get', KEYS[1])
if current == false or current ~= ARGV[1] then
    return 0
end
if redis.call('exists', KEYS[2]) == 1 then
    return 0
end
redis.call('set', KEYS[2], current, 'PX', ARGV[2])
redis.call('del', KEYS[1])
return 1
