package io.github.rafaeltavares91.aviationapi.airport.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import io.github.rafaeltavares91.aviationapi.airport.application.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.airport.application.exception.AirportUnavailableException;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportCache;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportCache.CachedAirport;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportProvider;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.airport.domain.Airport;
import io.github.rafaeltavares91.aviationapi.airport.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.airport.domain.InvalidIcaoCodeException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AirportServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-19T12:00:00Z");
    private static final Airport KMCI = new Airport(
            IcaoCode.of("KMCI"), "MCI", "Kansas City Intl", "MO", "US", 39.2976, -94.7139, 312);

    @Test
    void fetchesAirportAndCachesProviderResult() {
        FakeAirportCache cache = new FakeAirportCache();
        AirportService service = service(icao -> Optional.of(KMCI), cache);

        Airport result = service.findByIcao("kmci");

        assertEquals(KMCI, result);
        assertEquals(KMCI, cache.entries.get(IcaoCode.of("KMCI")).airport());
        assertEquals(NOW, cache.entries.get(IcaoCode.of("KMCI")).fetchedAt());
        assertEquals(Duration.ofDays(7), cache.retention);
    }

    @Test
    void returnsFreshCachedAirportWithoutCallingProvider() {
        FakeAirportCache cache = new FakeAirportCache();
        cache.entries.put(IcaoCode.of("KMCI"), new CachedAirport(KMCI, NOW.minus(Duration.ofHours(1))));
        AirportProvider provider = icao -> {
            throw new AssertionError("Provider should not be called for a fresh cache entry");
        };

        assertEquals(KMCI, service(provider, cache).findByIcao("KMCI"));
    }

    @Test
    void returnsRecentStaleCacheWhenProviderFails() {
        FakeAirportCache cache = new FakeAirportCache();
        cache.entries.put(IcaoCode.of("KMCI"), new CachedAirport(KMCI, NOW.minus(Duration.ofDays(2))));
        AirportProvider provider = icao -> {
            throw new AirportProviderException("provider unavailable", true);
        };

        assertEquals(KMCI, service(provider, cache).findByIcao("KMCI"));
    }

    @Test
    void reportsUnavailableWhenProviderFailsAndCacheIsTooOld() {
        FakeAirportCache cache = new FakeAirportCache();
        cache.entries.put(IcaoCode.of("KMCI"), new CachedAirport(KMCI, NOW.minus(Duration.ofDays(8))));
        AirportProvider provider = icao -> {
            throw new AirportProviderException("provider unavailable", true);
        };

        assertThrows(AirportUnavailableException.class, () -> service(provider, cache).findByIcao("KMCI"));
    }

    @Test
    void reportsNotFoundWhenProviderHasNoAirport() {
        AirportService service = service(icao -> Optional.empty(), new FakeAirportCache());

        assertThrows(AirportNotFoundException.class, () -> service.findByIcao("KMCI"));
    }

    @Test
    void rejectsInvalidIcaoBeforeCallingDependencies() {
        AirportProvider provider = icao -> {
            throw new AssertionError("Provider should not be called for invalid ICAO");
        };

        assertThrows(InvalidIcaoCodeException.class, () -> service(provider, new FakeAirportCache()).findByIcao("MCI"));
    }

    private AirportService service(AirportProvider provider, FakeAirportCache cache) {
        return new AirportService(provider, cache, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static final class FakeAirportCache implements AirportCache {
        private final Map<IcaoCode, CachedAirport> entries = new HashMap<>();
        private Duration retention;

        @Override
        public Optional<CachedAirport> findByIcao(IcaoCode icao) {
            return Optional.ofNullable(entries.get(icao));
        }

        @Override
        public void save(IcaoCode icao, Airport airport, Instant fetchedAt, Duration retention) {
            this.retention = retention;
            entries.put(icao, new CachedAirport(airport, fetchedAt));
        }
    }
}
