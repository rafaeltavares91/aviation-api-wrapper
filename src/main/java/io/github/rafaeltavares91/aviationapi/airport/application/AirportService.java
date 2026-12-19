package io.github.rafaeltavares91.aviationapi.airport.application;

import io.github.rafaeltavares91.aviationapi.airport.application.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.airport.application.exception.AirportUnavailableException;
import io.github.rafaeltavares91.aviationapi.airport.application.port.in.AirportLookup;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportCache;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportCache.CachedAirport;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportProvider;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.airport.domain.Airport;
import io.github.rafaeltavares91.aviationapi.airport.domain.IcaoCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public final class AirportService implements AirportLookup {
    private static final Duration FRESH_FOR = Duration.ofHours(24);
    private static final Duration RETAIN_FOR = Duration.ofDays(7);

    private final AirportProvider provider;
    private final AirportCache cache;
    private final Clock clock;

    public AirportService(AirportProvider provider, AirportCache cache, Clock clock) {
        this.provider = provider;
        this.cache = cache;
        this.clock = clock;
    }

    @Override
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
