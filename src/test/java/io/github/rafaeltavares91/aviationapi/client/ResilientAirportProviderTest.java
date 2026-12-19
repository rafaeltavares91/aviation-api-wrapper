package io.github.rafaeltavares91.aviationapi.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.rafaeltavares91.aviationapi.service.port.AirportProvider;
import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.client.ResilientAirportProvider;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ResilientAirportProviderTest {

    @Test
    void opensCircuitAfterConfiguredFailureThreshold() {
        AtomicInteger calls = new AtomicInteger();
        AirportProvider failingProvider = icao -> {
            calls.incrementAndGet();
            throw new AirportProviderException("provider down", false);
        };
        CircuitBreaker circuitBreaker = CircuitBreaker.of("test", CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .build());
        Retry retry = Retry.of("test", RetryConfig.custom().maxAttempts(1).build());
        ResilientAirportProvider provider = new ResilientAirportProvider(failingProvider, circuitBreaker, retry);

        assertThrows(AirportProviderException.class, () -> provider.findByIcao(IcaoCode.of("KMCI")));
        assertThrows(AirportProviderException.class, () -> provider.findByIcao(IcaoCode.of("KMCI")));
        assertThrows(AirportProviderException.class, () -> provider.findByIcao(IcaoCode.of("KMCI")));

        assertEquals(2, calls.get());
        assertEquals(CircuitBreaker.State.OPEN, circuitBreaker.getState());
    }
}
