package io.github.rafaeltavares91.aviationapi.airport.adapter.out.redis;

import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportCache;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.airport.domain.Airport;
import io.github.rafaeltavares91.aviationapi.airport.domain.IcaoCode;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RedisAirportCache implements AirportCache {
    private static final Logger log = LoggerFactory.getLogger(RedisAirportCache.class);
    private static final String KEY_PREFIX = "aviation:airports:";

    private final StringRedisTemplate redis;

    public RedisAirportCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<CachedAirport> findByIcao(IcaoCode icao) {
        String key = key(icao);
        try {
            Map<Object, Object> fields = redis.opsForHash().entries(key);
            if (fields.isEmpty()) {
                return Optional.empty();
            }
            IcaoCode cachedIcao = IcaoCode.of(text(fields, "icao"));
            Airport airport = new Airport(
                    cachedIcao,
                    text(fields, "iata"),
                    text(fields, "name"),
                    text(fields, "state"),
                    text(fields, "country"),
                    decimal(fields, "latitude"),
                    decimal(fields, "longitude"),
                    integer(fields, "elevationMeters"));
            return Optional.of(new CachedAirport(airport, Instant.parse(text(fields, "fetchedAt"))));
        } catch (RuntimeException exception) {
            log.warn("Could not read cached airport {}", icao.value(), exception);
            throw new AirportCacheException("Could not read airport cache", exception);
        }
    }

    @Override
    public void save(IcaoCode icao, Airport airport, Instant fetchedAt, Duration retention) {
        String key = key(icao);
        Map<String, String> fields = new HashMap<>();
        fields.put("icao", airport.icao().value());
        fields.put("fetchedAt", fetchedAt.toString());
        put(fields, "iata", airport.iata());
        put(fields, "name", airport.name());
        put(fields, "state", airport.state());
        put(fields, "country", airport.country());
        put(fields, "latitude", airport.latitude());
        put(fields, "longitude", airport.longitude());
        put(fields, "elevationMeters", airport.elevationMeters());

        try {
            redis.opsForHash().putAll(key, fields);
            if (!Boolean.TRUE.equals(redis.expire(key, retention))) {
                throw new IllegalStateException("Redis did not set airport cache expiration");
            }
        } catch (RuntimeException exception) {
            log.warn("Could not save cached airport {}", icao.value(), exception);
            throw new AirportCacheException("Could not save airport cache", exception);
        }
    }

    private String key(IcaoCode icao) {
        return KEY_PREFIX + icao.value();
    }

    private String text(Map<Object, Object> fields, String name) {
        Object value = fields.get(name);
        return value == null ? null : value.toString();
    }

    private Double decimal(Map<Object, Object> fields, String name) {
        String value = text(fields, name);
        return value == null ? null : Double.valueOf(value);
    }

    private Integer integer(Map<Object, Object> fields, String name) {
        String value = text(fields, name);
        return value == null ? null : Integer.valueOf(value);
    }

    private void put(Map<String, String> fields, String name, Object value) {
        if (value != null) {
            fields.put(name, value.toString());
        }
    }
}
