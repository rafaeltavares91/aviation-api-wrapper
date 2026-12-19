package io.github.rafaeltavares91.aviationapi.config;

import io.github.rafaeltavares91.aviationapi.adapter.provider.AviationApiProperties;
import io.github.rafaeltavares91.aviationapi.adapter.provider.AviationWeatherClient;
import io.github.rafaeltavares91.aviationapi.adapter.provider.ResilientAirportProvider;
import io.github.rafaeltavares91.aviationapi.application.AirportService;
import io.github.rafaeltavares91.aviationapi.application.port.AirportCache;
import io.github.rafaeltavares91.aviationapi.application.port.AirportProvider;
import io.github.rafaeltavares91.aviationapi.application.port.AirportProviderException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.time.Clock;
import java.time.Duration;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class ProviderConfiguration {

    @Bean
    RestClient aviationWeatherRestClient(AviationApiProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .defaultHeader("User-Agent", properties.userAgent())
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    AviationWeatherClient aviationWeatherClient(RestClient aviationWeatherRestClient) {
        return new AviationWeatherClient(aviationWeatherRestClient);
    }

    @Bean
    AirportProvider airportProvider(
            AviationWeatherClient client, CircuitBreaker circuitBreaker, Retry retry) {
        return new ResilientAirportProvider(client, circuitBreaker, retry);
    }

    @Bean
    CircuitBreakerRegistry aviationCircuitBreakerRegistry() {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(3)
                .recordException(exception -> exception instanceof AirportProviderException)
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
                .retryOnException(exception -> exception instanceof AirportProviderException providerException
                        && providerException.retryable())
                .build();
        return Retry.of("aviationWeather", config);
    }

    @Bean
    AirportService airportService(
            @Qualifier("airportProvider") AirportProvider provider, AirportCache cache, Clock clock) {
        return new AirportService(provider, cache, clock);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
