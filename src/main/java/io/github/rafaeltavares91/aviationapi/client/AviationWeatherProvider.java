package io.github.rafaeltavares91.aviationapi.client;

import io.github.rafaeltavares91.aviationapi.exception.AirportDataProviderException;
import io.github.rafaeltavares91.aviationapi.service.port.AirportDataProvider;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.Optional;
import java.util.function.Supplier;

public final class AviationWeatherProvider implements AirportDataProvider {
    private final AviationWeatherClient client;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;
    private final AviationWeatherRateLimiter limiter;

    public AviationWeatherProvider(
            AviationWeatherClient client, CircuitBreaker circuitBreaker, Retry retry, AviationWeatherRateLimiter limiter) {
        this.limiter = limiter;
        this.client = client;
        this.circuitBreaker = circuitBreaker;
        this.retry = retry;
    }

    @Override
    public Optional<Airport> findByIcao(IcaoCode icao) {
        Supplier<Optional<Airport>> call = () -> {
            limiter.acquire();
            return client.fetchByIcao(icao);
        };
        try {
            return Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(circuitBreaker, call)).get();
        } catch (CallNotPermittedException exception) {
            throw new AirportDataProviderException("Aviation Weather circuit is open", false, exception);
        }
    }
}
