package io.github.rafaeltavares91.aviationapi.airport.application.port.in;

import io.github.rafaeltavares91.aviationapi.airport.domain.Airport;

public interface AirportLookup {
    Airport findByIcao(String icao);
}
