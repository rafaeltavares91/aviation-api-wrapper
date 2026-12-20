package io.github.rafaeltavares91.aviationapi.config;

import io.github.rafaeltavares91.aviationapi.client.AviationWeatherRateLimiter;
import io.github.rafaeltavares91.aviationapi.config.properties.CircuitBreakerProperties;
import io.github.rafaeltavares91.aviationapi.exception.AirportDataProviderException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ResilienceConfiguration {

    @Bean
    CircuitBreakerRegistry aviationCircuitBreakerRegistry(CircuitBreakerProperties properties) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .slowCallDurationThreshold(properties.slowCallDuration())
                .slowCallRateThreshold(properties.slowCallRate())
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(3)
                .ignoreExceptions(AviationWeatherRateLimiter.OutboundRequestDeniedException.class)
                .recordException(exception -> exception instanceof AirportDataProviderException)
                .build();
        return CircuitBreakerRegistry.of(config);
    }

    @Bean
    CircuitBreaker aviationCircuitBreaker(CircuitBreakerRegistry registry, MeterRegistry meterRegistry) {
        TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(registry).bindTo(meterRegistry);
        return registry.circuitBreaker("aviationWeather");
    }

    @Bean
    Retry aviationRetry() {
        RetryConfig config = RetryConfig.custom()
                .maxAttempts(2)
                .waitDuration(Duration.ofMillis(200))
                .retryOnException(exception -> exception instanceof AirportDataProviderException providerException
                        && providerException.retryable())
                .build();
        return Retry.of("aviationWeather", config);
    }
}
