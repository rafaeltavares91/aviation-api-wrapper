package io.github.rafaeltavares91.aviationapi.service.port;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public interface AirportCache {
    Optional<CachedLookup> findByIcao(IcaoCode icao);

    void save(IcaoCode icao, CachedLookup lookup, Duration ttl);

    record CachedLookup(Optional<Airport> airport, Instant fetchedAt) {
        public CachedLookup {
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
