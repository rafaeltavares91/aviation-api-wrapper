package io.github.rafaeltavares91.aviationapi.airport.adapter.in.web;

import io.github.rafaeltavares91.aviationapi.airport.application.port.in.AirportLookup;
import io.github.rafaeltavares91.aviationapi.airport.domain.Airport;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/airports")
public class AirportController {
    private final AirportLookup airportLookup;

    public AirportController(AirportLookup airportLookup) {
        this.airportLookup = airportLookup;
    }

    @GetMapping("/{icao}")
    public ResponseEntity<AirportResponse> findByIcao(@PathVariable String icao) {
        Airport airport = airportLookup.findByIcao(icao);
        return ResponseEntity.ok(AirportResponse.from(airport));
    }

    public record AirportResponse(
            String icao,
            String iata,
            String name,
            String state,
            String country,
            Double latitude,
            Double longitude,
            Integer elevationMeters) {

        static AirportResponse from(Airport airport) {
            return new AirportResponse(
                    airport.icao().value(),
                    airport.iata(),
                    airport.name(),
                    airport.state(),
                    airport.country(),
                    airport.latitude(),
                    airport.longitude(),
                    airport.elevationMeters());
        }
    }
}
