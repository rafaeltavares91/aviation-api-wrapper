package io.github.rafaeltavares91.aviationapi.client.dto;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;

public record AviationWeatherAirportResponse(
        String icaoId,
        String iataId,
        String name,
        String state,
        String country,
        Double lat,
        Double lon,
        Number elev) {

    public Airport toAirport(IcaoCode requestedIcao) {
        var icao = icaoId == null || icaoId.isBlank() ? requestedIcao : IcaoCode.of(icaoId);
        return new Airport(
                icao,
                normalize(iataId),
                normalize(name),
                normalize(state),
                normalize(country),
                lat,
                lon,
                elev == null ? null : elev.intValue());
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
