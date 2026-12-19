package io.github.rafaeltavares91.aviationapi.service;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.exception.AirportUnavailableException;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache.CachedAirport;
import io.github.rafaeltavares91.aviationapi.exception.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.service.port.AirportProvider;
import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
public final class AirportService {
    private static final Duration FRESH_FOR = Duration.ofHours(24);
    private static final Duration RETAIN_FOR = Duration.ofDays(7);

    private final AirportProvider provider;
    private final AirportCache cache;
    private final Clock clock;

    public AirportService(@Qualifier("airportProvider") AirportProvider provider, AirportCache cache, Clock clock) {
        this.provider = provider;
        this.cache = cache;
        this.clock = clock;
    }

    public Airport findByIcao(String rawIcao) {
        IcaoCode icao = IcaoCode.of(rawIcao);
        Instant now = clock.instant();
        Optional<CachedAirport> cached = findCached(icao);

        if (cached.filter(value -> isFresh(value, now)).isPresent()) {
            return cached.orElseThrow().airport();
        }

        try {
            Airport airport = provider.findByIcao(icao).orElseThrow(() -> new AirportNotFoundException(icao));
            saveCached(icao, airport, clock.instant());
            return airport;
        } catch (AirportProviderException exception) {
            return cached.filter(value -> isUsableAsFallback(value, now))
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

    private void saveCached(IcaoCode icao, Airport airport, Instant fetchedAt) {
        try {
            cache.save(icao, airport, fetchedAt, RETAIN_FOR);
        } catch (AirportCacheException ignored) {
            // Cache is an optimization; a successful provider response remains usable.
        }
    }

    private boolean isFresh(CachedAirport cached, Instant now) {
        return !cached.fetchedAt().isBefore(now.minus(FRESH_FOR));
    }

    private boolean isUsableAsFallback(CachedAirport cached, Instant now) {
        return !cached.fetchedAt().isBefore(now.minus(RETAIN_FOR));
    }
}
