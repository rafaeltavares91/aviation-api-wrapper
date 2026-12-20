package io.github.rafaeltavares91.aviationapi.service.port;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import java.util.Optional;

public interface AirportDataProvider {
    Optional<Airport> findByIcao(IcaoCode icao);
}
