package io.github.rafaeltavares91.aviationapi.application.port.out;

import io.github.rafaeltavares91.aviationapi.domain.Airport;
import io.github.rafaeltavares91.aviationapi.domain.IcaoCode;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public interface AirportCache {
    Optional<CachedAirport> findByIcao(IcaoCode icao);

    void save(IcaoCode icao, Airport airport, Instant fetchedAt, Duration retention);

    record CachedAirport(Airport airport, Instant fetchedAt) {}
}
