package io.github.rafaeltavares91.aviationapi.cache;

import io.github.rafaeltavares91.aviationapi.exception.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

public class RedisAirportCache implements AirportCache {
    private static final Logger log = LoggerFactory.getLogger(RedisAirportCache.class);
    private static final String KEY_PREFIX = "aviation:airports:v2:";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public RedisAirportCache(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<CachedAirportResult> findByIcao(IcaoCode icao) {
        String key = key(icao);
        try {
            String value = redis.opsForValue().get(key);
            if (value == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(value, CachedAirportResult.class));
        } catch (JacksonException exception) {
            log.warn("Could not deserialize cached airport {}", icao.value(), exception);
            throw new AirportCacheException("Could not read airport cache", exception);
        } catch (RuntimeException exception) {
            log.warn("Could not read cached airport {}", icao.value(), exception);
            throw new AirportCacheException("Could not read airport cache", exception);
        }
    }

    @Override
    public void save(IcaoCode icao, CachedAirportResult lookup, Duration ttl) {
        try {
            redis.opsForValue().set(key(icao), objectMapper.writeValueAsString(lookup), ttl);
        } catch (JacksonException exception) {
            log.warn("Could not serialize cached airport {}", icao.value(), exception);
            throw new AirportCacheException("Could not save airport cache", exception);
        } catch (RuntimeException exception) {
            log.warn("Could not save cached airport {}", icao.value(), exception);
            throw new AirportCacheException("Could not save airport cache", exception);
        }
    }

    private String key(IcaoCode icao) {
        return KEY_PREFIX + icao.value();
    }
}
