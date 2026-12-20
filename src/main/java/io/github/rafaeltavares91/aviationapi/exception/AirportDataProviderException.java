package io.github.rafaeltavares91.aviationapi.exception;

public class AirportDataProviderException extends RuntimeException {
    private final boolean retryable;

    public AirportDataProviderException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public AirportDataProviderException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }

    public boolean retryable() {
        return retryable;
    }
}
