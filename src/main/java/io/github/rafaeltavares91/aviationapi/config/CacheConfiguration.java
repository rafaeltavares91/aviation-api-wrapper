package io.github.rafaeltavares91.aviationapi.config;

import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import io.github.rafaeltavares91.aviationapi.cache.RedisAirportCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
public class CacheConfiguration {

    @Bean
    AirportCache airportCache(StringRedisTemplate redis) {
        return new RedisAirportCache(redis);
    }
}
