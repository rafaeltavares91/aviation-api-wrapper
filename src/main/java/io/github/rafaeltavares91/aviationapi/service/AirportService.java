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

    public AirportService(
            AirportProvider provider, AirportCache cache, Clock clock, AirportCacheProperties cacheProperties) {
        this.provider = provider;
        this.cache = cache;
        this.clock = clock;
        this.cacheProperties = cacheProperties;
    }

    public Airport findByIcao(String rawIcao) {
        IcaoCode icao = IcaoCode.of(rawIcao);
        Instant now = clock.instant();
        Optional<CachedAirport> cached = findCached(icao);

        return cached.filter(entry -> entry.isWithin(now, cacheProperties.freshFor()))
                .map(CachedAirport::airport)
                .orElseGet(() -> refresh(icao, cached, now));
    }

    private Airport refresh(IcaoCode icao, Optional<CachedAirport> cached, Instant now) {
        try {
            Airport airport = provider.findByIcao(icao).orElseThrow(() -> new AirportNotFoundException(icao));
            saveCached(icao, airport);
            return airport;
        } catch (AirportProviderException exception) {
            return cached.filter(entry -> entry.isWithin(now, cacheProperties.retainFor()))
                    .map(CachedAirport::airport)
                    .orElseThrow(() -> new AirportUnavailableException(icao, exception));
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
