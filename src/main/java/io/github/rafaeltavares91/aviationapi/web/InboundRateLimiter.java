package io.github.rafaeltavares91.aviationapi.web;

import io.github.rafaeltavares91.aviationapi.config.properties.InboundRateLimitProperties;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
public class InboundRateLimiter {
    private static final Logger log = LoggerFactory.getLogger(InboundRateLimiter.class);
    private static final RedisScript<Long> CHECK_LIMIT = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            if count > tonumber(ARGV[2]) then
                return math.max(1, math.ceil(redis.call('PTTL', KEYS[1]) / 1000))
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final InboundRateLimitProperties properties;

    public InboundRateLimiter(StringRedisTemplate redis, InboundRateLimitProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public void check(String address) {
        try {
            Long retryAfter = redis.execute(CHECK_LIMIT, List.of("aviation:rate:" + address),
                    Long.toString(properties.window().toMillis()), Integer.toString(properties.requests()));
            if (retryAfter != null && retryAfter > 0) {
                throw new RateLimitExceededException(retryAfter);
            }
        } catch (DataAccessException exception) {
            log.warn("Rate limit unavailable, allowing lookup: {}", exception.getMessage());
        }
    }

    static final class RateLimitExceededException extends RuntimeException {
        final long retryAfterSeconds;

        RateLimitExceededException(long retryAfterSeconds) {
            super("Too many airport lookups");
            this.retryAfterSeconds = retryAfterSeconds;
        }
    }
}
