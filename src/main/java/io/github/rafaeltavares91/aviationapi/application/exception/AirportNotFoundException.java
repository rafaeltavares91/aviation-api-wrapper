package io.github.rafaeltavares91.aviationapi.application.exception;

import io.github.rafaeltavares91.aviationapi.domain.IcaoCode;

public class AirportNotFoundException extends RuntimeException {
    public AirportNotFoundException(IcaoCode icao) {
        super("No airport found for ICAO " + icao.value());
    }
}
