package io.github.rafaeltavares91.aviationapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

import io.github.rafaeltavares91.aviationapi.config.properties.AirportCacheProperties;
import io.github.rafaeltavares91.aviationapi.exception.AirportCacheException;
import io.github.rafaeltavares91.aviationapi.exception.AirportNotFoundException;
import io.github.rafaeltavares91.aviationapi.exception.AirportDataProviderException;
import io.github.rafaeltavares91.aviationapi.exception.AirportDataUnavailableException;
import io.github.rafaeltavares91.aviationapi.exception.InvalidIcaoCodeException;
import io.github.rafaeltavares91.aviationapi.metrics.AirportCacheMetrics;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache.CachedAirportResult;
import io.github.rafaeltavares91.aviationapi.service.port.AirportDataProvider;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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

    private final AirportDataProvider provider;
    private final AirportCache cache;
    private final AirportService service;
    private final SimpleMeterRegistry metrics = new SimpleMeterRegistry();

    AirportServiceTest(@Mock AirportDataProvider provider, @Mock AirportCache cache) {
        this.provider = provider;
        this.cache = cache;
        var properties = new AirportCacheProperties(Duration.ofHours(24), RETENTION, Duration.ofHours(1));
        service = new AirportService(
                provider,
                cache,
                Clock.fixed(NOW, ZoneOffset.UTC),
                properties,
                new AirportLookupCoordinator(metrics),
                new AirportCacheMetrics(metrics));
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

        verify(cache).save(ICAO, new CachedAirportResult(Optional.of(AIRPORT), NOW), RETENTION);
        assertThat(metrics.get("airport.cache.lookups").tag("result", "miss").counter().count()).isEqualTo(1);
    }

    @Test
    void servesCacheAtExactlyTwentyFourHours() {
        cachedSince(NOW.minus(Duration.ofHours(24)));

        assertThat(service.findByIcao("KMCI")).isEqualTo(AIRPORT);

        verifyNoInteractions(provider);
        assertThat(metrics.get("airport.cache.lookups").tag("result", "hit").counter().count()).isEqualTo(1);
    }

    @Test
    void refreshesCacheImmediatelyAfterTwentyFourHours() {
        cachedSince(NOW.minus(Duration.ofHours(24)).minusNanos(1));
        var updated = new Airport(ICAO, "MCI", "Updated", "MO", "US", 39.2976, -94.7139, 312);
        when(provider.findByIcao(ICAO)).thenReturn(Optional.of(updated));

        assertThat(service.findByIcao("KMCI")).isEqualTo(updated);

        verify(cache).save(ICAO, new CachedAirportResult(Optional.of(updated), NOW), RETENTION);
    }

    @Test
    void fallsBackAtExactlySevenDaysWhenProviderFails() {
        cachedSince(NOW.minus(RETENTION));
        when(provider.findByIcao(ICAO)).thenThrow(new AirportDataProviderException("timeout", true));

        assertThat(service.findByIcao("KMCI")).isEqualTo(AIRPORT);
        assertThat(metrics.get("airport.cache.fallbacks").counter().count()).isEqualTo(1);
    }

    @Test
    void rejectsFallbackOlderThanSevenDays() {
        cachedSince(NOW.minus(RETENTION).minusNanos(1));
        var failure = new AirportDataProviderException("timeout", true);
        when(provider.findByIcao(ICAO)).thenThrow(failure);

        assertThatThrownBy(() -> service.findByIcao("KMCI"))
                .isInstanceOf(AirportDataUnavailableException.class)
                .hasCause(failure);
    }

    @Test
    void doesNotServeStaleDataWhenProviderConfirmsAbsence() {
        cachedSince(NOW.minus(Duration.ofDays(2)));
        when(provider.findByIcao(ICAO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByIcao("KMCI")).isInstanceOf(AirportNotFoundException.class);
    }

    @Test
    void preservesNotFoundWhenNegativeCacheWriteFails() {
        when(provider.findByIcao(ICAO)).thenReturn(Optional.empty());
        doThrow(new AirportCacheException("write failed", new RuntimeException()))
                .when(cache).save(ICAO, new CachedAirportResult(Optional.empty(), NOW), Duration.ofHours(1));

        assertThatThrownBy(() -> service.findByIcao("KMCI")).isInstanceOf(AirportNotFoundException.class);
        verify(cache).save(ICAO, new CachedAirportResult(Optional.empty(), NOW), Duration.ofHours(1));
        assertThat(metrics.get("airport.cache.negative.writes").counter().count()).isZero();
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
                .when(cache).save(ICAO, new CachedAirportResult(Optional.of(AIRPORT), NOW), RETENTION);

        assertThat(service.findByIcao("KMCI")).isEqualTo(AIRPORT);
    }

    @Test
    void sharesOneRefreshForConcurrentRequestsToTheSameAirport() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(provider.findByIcao(ICAO)).thenAnswer(call -> {
            started.countDown();
            assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
            return Optional.of(AIRPORT);
        });

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> service.findByIcao("KMCI"));
            assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> service.findByIcao("kmci"));
            try {
                await().atMost(Duration.ofSeconds(2))
                        .until(() -> metrics.get("airport.lookups.shared").counter().count() == 1);
            } finally {
                release.countDown();
            }
            assertThat(first.get(2, TimeUnit.SECONDS)).isEqualTo(AIRPORT);
            assertThat(second.get(2, TimeUnit.SECONDS)).isEqualTo(AIRPORT);
        }
        verify(provider).findByIcao(ICAO);
        verify(cache).save(ICAO, new CachedAirportResult(Optional.of(AIRPORT), NOW), RETENTION);
    }

    @Test
    void failedLookupDoesNotBlockTheNextAttempt() {
        when(provider.findByIcao(ICAO))
                .thenThrow(new AirportDataProviderException("timeout", true))
                .thenReturn(Optional.of(AIRPORT));

        assertThatThrownBy(() -> service.findByIcao("KMCI")).isInstanceOf(AirportDataUnavailableException.class);
        assertThat(service.findByIcao("KMCI")).isEqualTo(AIRPORT);
    }

    private void cachedSince(Instant fetchedAt) {
        when(cache.findByIcao(ICAO)).thenReturn(Optional.of(new CachedAirportResult(Optional.of(AIRPORT), fetchedAt)));
    }
}
