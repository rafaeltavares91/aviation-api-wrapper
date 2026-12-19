package io.github.rafaeltavares91.aviationapi.service.domain;

import io.github.rafaeltavares91.aviationapi.exception.InvalidIcaoCodeException;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public record IcaoCode(String value) {
    private static final Pattern FORMAT = Pattern.compile("[A-Z]{4}");

    public IcaoCode {
        Objects.requireNonNull(value, "ICAO code is required");
        value = value.trim().toUpperCase(Locale.ROOT);
        if (!FORMAT.matcher(value).matches()) {
            throw new InvalidIcaoCodeException(value);
        }
    }

    public static IcaoCode of(String value) {
        return new IcaoCode(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
