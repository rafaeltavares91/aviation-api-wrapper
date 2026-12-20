package io.github.rafaeltavares91.aviationapi.service;

import io.github.rafaeltavares91.aviationapi.config.properties.AirportCacheProperties;
import io.github.rafaeltavares91.aviationapi.exception.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.exception.AirportUnavailableException;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache.CachedLookup;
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
    private final Counter negativeHits;
    private final Counter negativeWrites;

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
        this.negativeHits = registry.counter("airport.cache.lookups", "result", "negative");
        this.negativeWrites = registry.counter("airport.cache.negative.writes");
    }

    public Airport findByIcao(String rawIcao) {
        IcaoCode icao = IcaoCode.of(rawIcao);
        return lookups.share(icao, () -> lookup(icao));
    }

    private Airport lookup(IcaoCode icao) {
        Instant now = clock.instant();
        Optional<CachedLookup> cached = findCached(icao);

        if (cached.isPresent() && cached.get().isNegative()) {
            negativeHits.increment();
            throw new AirportNotFoundException(icao);
        }

        var fresh = cached.filter(entry -> entry.isWithin(now, cacheProperties.freshFor()))
                .flatMap(CachedLookup::airport);
        if (fresh.isPresent()) {
            hits.increment();
            return fresh.get();
        }
        misses.increment();
        return refresh(icao, cached, now);
    }

    private Airport refresh(IcaoCode icao, Optional<CachedLookup> cached, Instant now) {
        try {
            Optional<Airport> result = provider.findByIcao(icao);
            saveCached(icao, result);
            return result.orElseThrow(() -> new AirportNotFoundException(icao));
        } catch (AirportProviderException exception) {
            Airport fallback = cached.filter(entry -> entry.isWithin(now, cacheProperties.retainFor()))
                    .flatMap(CachedLookup::airport)
                    .orElseThrow(() -> new AirportUnavailableException(icao, exception));
            fallbacks.increment();
            return fallback;
        }
    }

    private Optional<CachedLookup> findCached(IcaoCode icao) {
        try {
            return cache.findByIcao(icao);
        } catch (AirportCacheException exception) {
            return Optional.empty();
        }
    }

    private void saveCached(IcaoCode icao, Optional<Airport> result) {
        try {
            var ttl = result.isPresent() ? cacheProperties.retainFor() : cacheProperties.negativeTtl();
            cache.save(icao, new CachedLookup(result, clock.instant()), ttl);
            if (result.isEmpty()) {
                negativeWrites.increment();
            }
        } catch (AirportCacheException ignored) {
            // Preserve the provider's result even when Redis cannot store it.
        }
    }
}
