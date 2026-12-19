package io.github.rafaeltavares91.aviationapi.airport.application.exception;

import io.github.rafaeltavares91.aviationapi.airport.domain.IcaoCode;

public class AirportNotFoundException extends RuntimeException {
    public AirportNotFoundException(IcaoCode icao) {
        super("No airport found for ICAO " + icao.value());
    }
}
