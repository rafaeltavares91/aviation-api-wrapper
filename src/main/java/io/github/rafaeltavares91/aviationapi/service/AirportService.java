package io.github.rafaeltavares91.aviationapi.service;

import io.github.rafaeltavares91.aviationapi.config.properties.AirportCacheProperties;
import io.github.rafaeltavares91.aviationapi.exception.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.exception.AirportUnavailableException;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache.CachedAirport;
import io.github.rafaeltavares91.aviationapi.service.port.AirportProvider;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public final class AirportService {
    private final AirportProvider provider;
    private final AirportCache cache;
    private final Clock clock;
    private final AirportCacheProperties cacheProperties;
    private final AirportLookups lookups;
    private final Counter hits;
    private final Counter misses;
    private final Counter fallbacks;

    public AirportService(
            AirportProvider provider, AirportCache cache, Clock clock,
            AirportCacheProperties cacheProperties, MeterRegistry registry) {
        this.provider = provider;
        this.cache = cache;
        this.clock = clock;
        this.cacheProperties = cacheProperties;
        this.lookups = new AirportLookups(registry);
        this.hits = registry.counter("airport.cache.lookups", "result", "hit");
        this.misses = registry.counter("airport.cache.lookups", "result", "miss");
        this.fallbacks = registry.counter("airport.cache.fallbacks");
    }

    public Airport findByIcao(String rawIcao) {
        IcaoCode icao = IcaoCode.of(rawIcao);
        return lookups.share(icao, () -> lookup(icao));
    }

    private Airport lookup(IcaoCode icao) {
        Instant now = clock.instant();
        Optional<CachedAirport> cached = findCached(icao);

        if (cached.isPresent() && cached.get().isWithin(now, cacheProperties.freshFor())) {
            hits.increment();
            return cached.get().airport();
        }
        misses.increment();
        return refresh(icao, cached, now);
    }

    private Airport refresh(IcaoCode icao, Optional<CachedAirport> cached, Instant now) {
        try {
            Airport airport = provider.findByIcao(icao).orElseThrow(() -> new AirportNotFoundException(icao));
            saveCached(icao, airport);
            return airport;
        } catch (AirportProviderException exception) {
            Airport fallback = cached.filter(entry -> entry.isWithin(now, cacheProperties.retainFor()))
                    .map(CachedAirport::airport)
                    .orElseThrow(() -> new AirportUnavailableException(icao, exception));
            fallbacks.increment();
            return fallback;
        }
    }

    private Optional<CachedAirport> findCached(IcaoCode icao) {
        try {
            return cache.findByIcao(icao);
        } catch (AirportCacheException exception) {
            return Optional.empty();
        }
    }

    private void saveCached(IcaoCode icao, Airport airport) {
        try {
            cache.save(icao, airport, clock.instant(), cacheProperties.retainFor());
        } catch (AirportCacheException ignored) {
            // Cache is an optimization; a successful provider response remains usable.
        }
    }
}
