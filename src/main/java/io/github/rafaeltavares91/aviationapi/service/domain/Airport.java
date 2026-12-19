package io.github.rafaeltavares91.aviationapi.service.domain;

import java.util.Objects;

public record Airport(
        IcaoCode icao,
        String iata,
        String name,
        String state,
        String country,
        Double latitude,
        Double longitude,
        Integer elevationMeters) {

    public Airport {
        Objects.requireNonNull(icao, "icao is required");
    }
}
