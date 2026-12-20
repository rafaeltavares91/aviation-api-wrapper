package io.github.rafaeltavares91.aviationapi.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aviation.api")
public record AviationWeatherProperties(
        String baseUrl, String userAgent, Duration connectTimeout, Duration readTimeout, int requestsPerMinute) {
    public AviationWeatherProperties {
        if (requestsPerMinute < 1 || requestsPerMinute > 100) {
            throw new IllegalArgumentException("requests-per-minute must be between 1 and 100");
        }
        if (connectTimeout.toMillis() < 1 || readTimeout.toMillis() < 1) {
            throw new IllegalArgumentException("Aviation API timeouts must be at least 1ms");
        }
    }
}
