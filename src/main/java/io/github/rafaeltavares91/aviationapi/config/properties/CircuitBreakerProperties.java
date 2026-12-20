package io.github.rafaeltavares91.aviationapi.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("aviation.circuit-breaker")
public record CircuitBreakerProperties(Duration slowCallDuration, float slowCallRate) {}
