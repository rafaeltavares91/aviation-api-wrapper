package io.github.rafaeltavares91.aviationapi.service.port;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public interface AirportCache {
    Optional<CachedAirport> findByIcao(IcaoCode icao);

    void save(IcaoCode icao, Airport airport, Instant fetchedAt, Duration retention);

    record CachedAirport(Airport airport, Instant fetchedAt) {
        public boolean isWithin(Instant now, Duration maxAge) {
            return !fetchedAt.isBefore(now.minus(maxAge));
        }
    }
}
