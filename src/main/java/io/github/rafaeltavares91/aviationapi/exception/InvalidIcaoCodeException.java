package io.github.rafaeltavares91.aviationapi.exception;

public class InvalidIcaoCodeException extends RuntimeException {
    public InvalidIcaoCodeException(String value) {
        super("ICAO code must contain exactly four letters: " + value);
    }
}
