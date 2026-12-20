package io.github.rafaeltavares91.aviationapi.client;

import io.github.rafaeltavares91.aviationapi.config.properties.AviationWeatherProperties;
import io.github.rafaeltavares91.aviationapi.exception.AirportDataProviderException;
import io.github.rafaeltavares91.aviationapi.metrics.AviationWeatherRateLimitMetrics;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
public class AviationWeatherRateLimiter {
    private static final Logger log = LoggerFactory.getLogger(AviationWeatherRateLimiter.class);
    private static final String KEY = "aviation:outbound:aviation-weather";
    private static final RedisScript<Long> RESERVE = RedisScript.of("""
            local time = redis.call('TIME')
            local now = time[1] * 1000000 + time[2]
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - 60000000)
            if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[1]) then return 0 end
            redis.call('ZADD', KEYS[1], now, ARGV[2])
            redis.call('EXPIRE', KEYS[1], 61)
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final String limit;
    private final AviationWeatherRateLimitMetrics metrics;

    public AviationWeatherRateLimiter(
            StringRedisTemplate redis,
            AviationWeatherProperties properties,
            AviationWeatherRateLimitMetrics metrics) {
        this.redis = redis;
        this.limit = Integer.toString(properties.requestsPerMinute());
        this.metrics = metrics;
    }

    public void acquire() {
        Long result;
        try {
            result = redis.execute(RESERVE, List.of(KEY), limit, UUID.randomUUID().toString());
        } catch (DataAccessException exception) {
            metrics.recordUnavailable();
            log.warn("Could not reserve Aviation Weather quota: {}", exception.getMessage());
            throw new OutboundRequestDeniedException("Aviation Weather quota unavailable", exception);
        }
        if (result == null) {
            metrics.recordUnavailable();
            throw new OutboundRequestDeniedException("Missing Aviation Weather quota response", null);
        }
        if (result == 0) {
            metrics.recordRejected();
            throw new OutboundRequestDeniedException("Aviation Weather quota exhausted", null);
        }
        metrics.recordAllowed();
    }

    public static final class OutboundRequestDeniedException extends AirportDataProviderException {
        private OutboundRequestDeniedException(String message, Throwable cause) {
            super(message, false, cause);
        }
    }
}
