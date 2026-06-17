package com.reliablepayments.ratelimit;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Per-merchant fixed-window rate limiter backed by Redis. The INCR + conditional
 * EXPIRE is performed by a single Lua script, so the check-and-increment is
 * atomic across all application instances sharing the Redis.
 */
@Component
public class RedisRateLimiter {

    private final StringRedisTemplate redis;
    private final RedisScript<List> script;

    public RedisRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
        DefaultRedisScript<List> s = new DefaultRedisScript<>();
        s.setScriptSource(new ResourceScriptSource(new ClassPathResource("redis/rate_limit.lua")));
        s.setResultType(List.class);
        this.script = s;
    }

    public RateLimitResult check(String bucketKey, int limit, int windowSeconds) {
        @SuppressWarnings("unchecked")
        List<Long> result = redis.execute(script,
                List.of("ratelimit:" + bucketKey), String.valueOf(windowSeconds));

        long current = result.get(0);
        long ttl = result.get(1);
        boolean allowed = current <= limit;
        long retryAfter = allowed ? 0 : Math.max(ttl, 1);
        return new RateLimitResult(allowed, current, limit, retryAfter);
    }
}
