package io.github.rafaeltavares91.aviationapi.service;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

@Component
public final class AirportLookupCoordinator {
    private final ConcurrentHashMap<IcaoCode, CompletableFuture<Airport>> pending = new ConcurrentHashMap<>();
    private final Counter shared;

    public AirportLookupCoordinator(MeterRegistry registry) {
        shared = registry.counter("airport.lookups.shared");
    }

    public Airport share(IcaoCode icao, Supplier<Airport> lookup) {
        var result = new CompletableFuture<Airport>();
        var existing = pending.putIfAbsent(icao, result);
        if (existing != null) {
            shared.increment();
            return await(existing);
        }

        try {
            Airport airport = lookup.get();
            result.complete(airport);
            return airport;
        } catch (RuntimeException | Error failure) {
            result.completeExceptionally(failure);
            throw failure;
        } finally {
            pending.remove(icao, result);
        }
    }

    private Airport await(CompletableFuture<Airport> result) {
        try {
            return result.join();
        } catch (CompletionException failure) {
            if (failure.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw failure;
        }
    }
}
