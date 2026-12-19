package io.github.rafaeltavares91.aviationapi.airport.application.exception;

import io.github.rafaeltavares91.aviationapi.airport.domain.IcaoCode;

public class AirportUnavailableException extends RuntimeException {
    public AirportUnavailableException(IcaoCode icao, Throwable cause) {
        super("Airport data is temporarily unavailable for ICAO " + icao.value(), cause);
    }
}
