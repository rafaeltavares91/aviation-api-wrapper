package io.github.rafaeltavares91.aviationapi.exception;

import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;

public class AirportNotFoundException extends RuntimeException {
    public AirportNotFoundException(IcaoCode icao) {
        super("No airport found for ICAO " + icao.value());
    }
}
