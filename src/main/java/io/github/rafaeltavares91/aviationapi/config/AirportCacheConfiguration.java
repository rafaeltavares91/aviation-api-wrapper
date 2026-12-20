package io.github.rafaeltavares91.aviationapi.config;

import io.github.rafaeltavares91.aviationapi.cache.RedisAirportCache;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class AirportCacheConfiguration {

    @Bean
    AirportCache airportCache(StringRedisTemplate redis, ObjectMapper objectMapper) {
        return new RedisAirportCache(redis, objectMapper);
    }
}
