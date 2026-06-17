-- Atomic fixed-window rate limiter.
-- KEYS[1] = counter key (per merchant)
-- ARGV[1] = window length in seconds
-- Returns { current_count, ttl_seconds }
--
-- INCR and the conditional EXPIRE run as a single atomic script, so concurrent
-- requests for the same merchant can never race past the limit or lose the TTL.

local current = redis.call('INCR', KEYS[1])
if current == 1 then
    redis.call('EXPIRE', KEYS[1], ARGV[1])
end
local ttl = redis.call('TTL', KEYS[1])
return { current, ttl }
