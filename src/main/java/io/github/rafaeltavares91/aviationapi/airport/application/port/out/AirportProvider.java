package io.github.rafaeltavares91.aviationapi.airport.application.port.out;

import io.github.rafaeltavares91.aviationapi.airport.domain.Airport;
import io.github.rafaeltavares91.aviationapi.airport.domain.IcaoCode;
import java.util.Optional;

public interface AirportProvider {
    Optional<Airport> findByIcao(IcaoCode icao);
}
