package io.github.rafaeltavares91.aviationapi.airport.application.port.out;

public class AirportProviderException extends RuntimeException {
    private final boolean retryable;

    public AirportProviderException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public AirportProviderException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }

    public boolean retryable() {
        return retryable;
    }
}
