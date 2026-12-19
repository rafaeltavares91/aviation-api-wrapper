package io.github.rafaeltavares91.aviationapi.application.port;

import io.github.rafaeltavares91.aviationapi.domain.Airport;
import io.github.rafaeltavares91.aviationapi.domain.IcaoCode;
import java.util.Optional;

public interface AirportProvider {
    Optional<Airport> findByIcao(IcaoCode icao);
}
