package io.github.rafaeltavares91.aviationapi.airport.adapter.out.aviationweather;

import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportProvider;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.airport.domain.Airport;
import io.github.rafaeltavares91.aviationapi.airport.domain.IcaoCode;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.Optional;
import java.util.function.Supplier;

public final class ResilientAirportProvider implements AirportProvider {
    private final AirportProvider delegate;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    public ResilientAirportProvider(AirportProvider delegate, CircuitBreaker circuitBreaker, Retry retry) {
        this.delegate = delegate;
        this.circuitBreaker = circuitBreaker;
        this.retry = retry;
    }

    @Override
    public Optional<Airport> findByIcao(IcaoCode icao) {
        Supplier<Optional<Airport>> call = () -> delegate.findByIcao(icao);
        try {
            return Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(circuitBreaker, call)).get();
        } catch (CallNotPermittedException exception) {
            throw new AirportProviderException("Aviation Weather circuit is open", false, exception);
        }
    }
}
