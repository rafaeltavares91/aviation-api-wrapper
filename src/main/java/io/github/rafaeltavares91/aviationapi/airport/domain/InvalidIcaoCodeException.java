package io.github.rafaeltavares91.aviationapi.airport.domain;

public class InvalidIcaoCodeException extends RuntimeException {
    public InvalidIcaoCodeException(String value) {
        super("ICAO code must contain exactly four letters: " + value);
    }
}
