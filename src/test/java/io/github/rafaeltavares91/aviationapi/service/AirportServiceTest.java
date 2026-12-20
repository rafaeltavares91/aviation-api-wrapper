package io.github.rafaeltavares91.aviationapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import io.github.rafaeltavares91.aviationapi.config.properties.AirportCacheProperties;
import io.github.rafaeltavares91.aviationapi.exception.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.exception.AirportUnavailableException;
import io.github.rafaeltavares91.aviationapi.exception.InvalidIcaoCodeException;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache.CachedAirport;
import io.github.rafaeltavares91.aviationapi.service.port.AirportProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AirportServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-19T12:00:00Z");
    private static final Duration RETENTION = Duration.ofDays(7);
    private static final IcaoCode ICAO = IcaoCode.of("KMCI");
    private static final Airport AIRPORT = new Airport(
            ICAO, "MCI", "Kansas City Intl", "MO", "US", 39.2976, -94.7139, 312);

    private final AirportProvider provider;
    private final AirportCache cache;
    private final AirportService service;

    AirportServiceTest(@Mock AirportProvider provider, @Mock AirportCache cache) {
        this.provider = provider;
        this.cache = cache;
        var properties = new AirportCacheProperties(Duration.ofHours(24), RETENTION);
        service = new AirportService(provider, cache, Clock.fixed(NOW, ZoneOffset.UTC), properties);
    }

    @Test
    void rejectsInvalidIcaoBeforeCallingDependencies() {
        assertThatThrownBy(() -> service.findByIcao("MCI")).isInstanceOf(InvalidIcaoCodeException.class);

        verifyNoInteractions(cache, provider);
    }

    @Test
    void cachesProviderResultUnderNormalizedIcao() {
        when(provider.findByIcao(ICAO)).thenReturn(Optional.of(AIRPORT));

        assertThat(service.findByIcao("kmci")).isEqualTo(AIRPORT);

        verify(cache).save(ICAO, AIRPORT, NOW, RETENTION);
    }

    @Test
    void servesCacheAtExactlyTwentyFourHours() {
        cachedSince(NOW.minus(Duration.ofHours(24)));

        assertThat(service.findByIcao("KMCI")).isEqualTo(AIRPORT);

        verifyNoInteractions(provider);
    }

    @Test
    void refreshesCacheImmediatelyAfterTwentyFourHours() {
        cachedSince(NOW.minus(Duration.ofHours(24)).minusNanos(1));
        var updated = new Airport(ICAO, "MCI", "Updated", "MO", "US", 39.2976, -94.7139, 312);
        when(provider.findByIcao(ICAO)).thenReturn(Optional.of(updated));

        assertThat(service.findByIcao("KMCI")).isEqualTo(updated);

        verify(cache).save(ICAO, updated, NOW, RETENTION);
    }

    @Test
    void fallsBackAtExactlySevenDaysWhenProviderFails() {
        cachedSince(NOW.minus(RETENTION));
        when(provider.findByIcao(ICAO)).thenThrow(new AirportProviderException("timeout", true));

        assertThat(service.findByIcao("KMCI")).isEqualTo(AIRPORT);
    }

    @Test
    void rejectsFallbackOlderThanSevenDays() {
        cachedSince(NOW.minus(RETENTION).minusNanos(1));
        var failure = new AirportProviderException("timeout", true);
        when(provider.findByIcao(ICAO)).thenThrow(failure);

        assertThatThrownBy(() -> service.findByIcao("KMCI"))
                .isInstanceOf(AirportUnavailableException.class)
                .hasCause(failure);
    }

    @Test
    void doesNotServeStaleDataWhenProviderConfirmsAbsence() {
        cachedSince(NOW.minus(Duration.ofDays(2)));
        when(provider.findByIcao(ICAO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByIcao("KMCI")).isInstanceOf(AirportNotFoundException.class);
    }

    @Test
    void fetchesFromProviderWhenCacheReadFails() {
        when(cache.findByIcao(ICAO)).thenThrow(new AirportCacheException("read failed", new RuntimeException()));
        when(provider.findByIcao(ICAO)).thenReturn(Optional.of(AIRPORT));

        assertThat(service.findByIcao("KMCI")).isEqualTo(AIRPORT);
    }

    @Test
    void returnsProviderResultWhenCacheWriteFails() {
        when(provider.findByIcao(ICAO)).thenReturn(Optional.of(AIRPORT));
        doThrow(new AirportCacheException("write failed", new RuntimeException()))
                .when(cache).save(ICAO, AIRPORT, NOW, RETENTION);

        assertThat(service.findByIcao("KMCI")).isEqualTo(AIRPORT);
    }

    private void cachedSince(Instant fetchedAt) {
        when(cache.findByIcao(ICAO)).thenReturn(Optional.of(new CachedAirport(AIRPORT, fetchedAt)));
    }
}
