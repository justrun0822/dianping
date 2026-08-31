-- KEYS[1] temporary bitmap
-- KEYS[2] stable bitmap
-- KEYS[3] ready marker
-- KEYS[4] active-building pointer
if redis.call('exists', KEYS[1]) == 1 then
    redis.call('rename', KEYS[1], KEYS[2])
else
    redis.call('del', KEYS[2])
end
redis.call('del', KEYS[4])
redis.call('set', KEYS[3], '1')
return 1
