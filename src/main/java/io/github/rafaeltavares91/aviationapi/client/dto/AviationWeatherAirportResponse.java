package io.github.rafaeltavares91.aviationapi.client.dto;

public record AviationWeatherAirportResponse(
        String icaoId,
        String iataId,
        String name,
        String state,
        String country,
        Number lat,
        Number lon,
        Number elev) {}
