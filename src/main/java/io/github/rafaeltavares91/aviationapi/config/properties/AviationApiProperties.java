package io.github.rafaeltavares91.aviationapi.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aviation.api")
public record AviationApiProperties(String baseUrl, String userAgent, Duration connectTimeout, Duration readTimeout) {
    public AviationApiProperties {
        if (connectTimeout.toMillis() < 1 || readTimeout.toMillis() < 1) {
            throw new IllegalArgumentException("Aviation API timeouts must be at least 1ms");
        }
    }
}
