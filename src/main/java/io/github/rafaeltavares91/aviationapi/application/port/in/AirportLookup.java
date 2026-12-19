package io.github.rafaeltavares91.aviationapi.application.port.in;

import io.github.rafaeltavares91.aviationapi.domain.Airport;

public interface AirportLookup {
    Airport findByIcao(String icao);
}
