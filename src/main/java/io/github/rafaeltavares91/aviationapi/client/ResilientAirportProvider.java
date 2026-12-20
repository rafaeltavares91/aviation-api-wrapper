package io.github.rafaeltavares91.aviationapi.client;

import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.service.port.AirportProvider;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.Optional;
import java.util.function.Supplier;

public final class ResilientAirportProvider implements AirportProvider {
    private final AviationWeatherClient client;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;
    private final OutboundRateLimiter limiter;

    public ResilientAirportProvider(
            AviationWeatherClient client, CircuitBreaker circuitBreaker, Retry retry, OutboundRateLimiter limiter) {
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
            throw new AirportProviderException("Aviation Weather circuit is open", false, exception);
        }
    }
}
