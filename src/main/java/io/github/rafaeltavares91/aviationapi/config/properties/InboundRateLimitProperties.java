package io.github.rafaeltavares91.aviationapi.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("aviation.rate-limit")
public record InboundRateLimitProperties(int requests, Duration window) {
    public InboundRateLimitProperties {
        if (requests < 1 || window.toMillis() < 1) {
            throw new IllegalArgumentException("Rate limit requires at least one request and a window of at least 1ms");
        }
    }
}
