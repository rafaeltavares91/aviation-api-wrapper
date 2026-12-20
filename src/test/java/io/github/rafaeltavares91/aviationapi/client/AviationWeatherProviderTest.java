package io.github.rafaeltavares91.aviationapi.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.rafaeltavares91.aviationapi.exception.AirportDataProviderException;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.junit.jupiter.api.Test;

class AviationWeatherProviderTest {
    @Test
    void openCircuitBlocksFurtherRequestsToTheClient() {
        var icao = IcaoCode.of("KMCI");
        var client = mock(AviationWeatherClient.class);
        when(client.fetchByIcao(icao)).thenThrow(new AirportDataProviderException("provider down", false));
        var breaker = CircuitBreaker.of("test", CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .build());
        var retry = Retry.of("test", RetryConfig.custom().maxAttempts(1).build());
        var limiter = mock(AviationWeatherRateLimiter.class);
        var provider = new AviationWeatherProvider(client, breaker, retry, limiter);

        assertThatThrownBy(() -> provider.findByIcao(icao)).isInstanceOf(AirportDataProviderException.class);
        assertThatThrownBy(() -> provider.findByIcao(icao)).isInstanceOf(AirportDataProviderException.class);
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        assertThatThrownBy(() -> provider.findByIcao(icao))
                .isInstanceOf(AirportDataProviderException.class)
                .hasCauseInstanceOf(CallNotPermittedException.class);
        verify(client, times(2)).fetchByIcao(icao);
        verify(limiter, times(2)).acquire();
    }
}
