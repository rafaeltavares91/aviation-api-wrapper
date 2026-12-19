package io.github.rafaeltavares91.aviationapi.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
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
        AviationWeatherClient client = mock(AviationWeatherClient.class);
        doAnswer(invocation -> {
            calls.incrementAndGet();
            throw new AirportProviderException("provider down", false);
        }).when(client).fetchByIcao(any(IcaoCode.class));
        CircuitBreaker circuitBreaker = CircuitBreaker.of("test", CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .build());
        Retry retry = Retry.of("test", RetryConfig.custom().maxAttempts(1).build());
        ResilientAirportProvider provider = new ResilientAirportProvider(client, circuitBreaker, retry);

        assertThrows(AirportProviderException.class, () -> provider.findByIcao(IcaoCode.of("KMCI")));
        assertThrows(AirportProviderException.class, () -> provider.findByIcao(IcaoCode.of("KMCI")));
        assertThrows(AirportProviderException.class, () -> provider.findByIcao(IcaoCode.of("KMCI")));

        assertEquals(2, calls.get());
        assertEquals(CircuitBreaker.State.OPEN, circuitBreaker.getState());
    }
}
