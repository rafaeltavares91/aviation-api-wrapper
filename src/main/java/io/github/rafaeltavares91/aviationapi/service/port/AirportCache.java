package io.github.rafaeltavares91.aviationapi.service.port;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public interface AirportCache {
    Optional<CachedAirportResult> findByIcao(IcaoCode icao);

    void save(IcaoCode icao, CachedAirportResult lookup, Duration ttl);

    record CachedAirportResult(Optional<Airport> airport, Instant fetchedAt) {
        public CachedAirportResult {
            Objects.requireNonNull(airport);
            Objects.requireNonNull(fetchedAt);
        }

        public boolean isNegative() {
            return airport.isEmpty();
        }

        public boolean isWithin(Instant now, Duration maxAge) {
            return !fetchedAt.isBefore(now.minus(maxAge));
        }
    }
}
