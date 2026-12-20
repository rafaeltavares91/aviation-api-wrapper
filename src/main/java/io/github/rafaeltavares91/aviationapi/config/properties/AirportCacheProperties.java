package io.github.rafaeltavares91.aviationapi.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aviation.cache")
public record AirportCacheProperties(Duration freshFor, Duration retainFor, Duration negativeTtl) {
    public AirportCacheProperties {
        if (negativeTtl.toMillis() < 1) {
            throw new IllegalArgumentException("negative-ttl must be at least 1ms");
        }
        if (freshFor.isNegative()) {
            throw new IllegalArgumentException("fresh-for must not be negative");
        }
        if (retainFor.toMillis() < 1 || retainFor.compareTo(freshFor) < 0) {
            throw new IllegalArgumentException("retain-for must be at least 1ms and no shorter than fresh-for");
        }
    }
}
