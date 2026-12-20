package io.github.rafaeltavares91.aviationapi.service;

import io.github.rafaeltavares91.aviationapi.config.properties.AirportCacheProperties;
import io.github.rafaeltavares91.aviationapi.exception.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.exception.AirportDataProviderException;
import io.github.rafaeltavares91.aviationapi.exception.AirportDataUnavailableException;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache.CachedAirportResult;
import io.github.rafaeltavares91.aviationapi.service.port.AirportDataProvider;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public final class AirportService {
    private final AirportDataProvider provider;
    private final AirportCache cache;
    private final Clock clock;
    private final AirportCacheProperties cacheProperties;
    private final AirportLookupCoordinator lookups;
    private final Counter hits;
    private final Counter misses;
    private final Counter fallbacks;
    private final Counter negativeHits;
    private final Counter negativeWrites;

    public AirportService(
            AirportDataProvider provider, AirportCache cache, Clock clock,
            AirportCacheProperties cacheProperties, MeterRegistry registry) {
        this.provider = provider;
        this.cache = cache;
        this.clock = clock;
        this.cacheProperties = cacheProperties;
        this.lookups = new AirportLookupCoordinator(registry);
        this.hits = registry.counter("airport.cache.lookups", "result", "hit");
        this.misses = registry.counter("airport.cache.lookups", "result", "miss");
        this.fallbacks = registry.counter("airport.cache.fallbacks");
        this.negativeHits = registry.counter("airport.cache.lookups", "result", "negative");
        this.negativeWrites = registry.counter("airport.cache.negative.writes");
    }

    public Airport findByIcao(String rawIcao) {
        IcaoCode icao = IcaoCode.of(rawIcao);
        return lookups.share(icao, () -> lookup(icao));
    }

    private Airport lookup(IcaoCode icao) {
        Instant now = clock.instant();
        Optional<CachedAirportResult> cached = findCached(icao);

        if (cached.isPresent() && cached.get().isNegative()) {
            negativeHits.increment();
            throw new AirportNotFoundException(icao);
        }

        var fresh = cached.filter(entry -> entry.isWithin(now, cacheProperties.freshFor()))
                .flatMap(CachedAirportResult::airport);
        if (fresh.isPresent()) {
            hits.increment();
            return fresh.get();
        }
        misses.increment();
        return refresh(icao, cached, now);
    }

    private Airport refresh(IcaoCode icao, Optional<CachedAirportResult> cached, Instant now) {
        try {
            Optional<Airport> result = provider.findByIcao(icao);
            saveCached(icao, result);
            return result.orElseThrow(() -> new AirportNotFoundException(icao));
        } catch (AirportDataProviderException exception) {
            Airport fallback = cached.filter(entry -> entry.isWithin(now, cacheProperties.retainFor()))
                    .flatMap(CachedAirportResult::airport)
                    .orElseThrow(() -> new AirportDataUnavailableException(icao, exception));
            fallbacks.increment();
            return fallback;
        }
    }

    private Optional<CachedAirportResult> findCached(IcaoCode icao) {
        try {
            return cache.findByIcao(icao);
        } catch (AirportCacheException exception) {
            return Optional.empty();
        }
    }

    private void saveCached(IcaoCode icao, Optional<Airport> result) {
        try {
            var ttl = result.isPresent() ? cacheProperties.retainFor() : cacheProperties.negativeTtl();
            cache.save(icao, new CachedAirportResult(result, clock.instant()), ttl);
            if (result.isEmpty()) {
                negativeWrites.increment();
            }
        } catch (AirportCacheException ignored) {
            // Preserve the provider's result even when Redis cannot store it.
        }
    }
}
