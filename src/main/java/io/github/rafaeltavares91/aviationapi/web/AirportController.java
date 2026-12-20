package io.github.rafaeltavares91.aviationapi.web;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.AirportService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/airports")
public class AirportController {

    private final AirportService airportService;
    private final AirportRateLimiter rateLimiter;

    public AirportController(AirportService airportService, AirportRateLimiter rateLimiter) {
        this.airportService = airportService;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping("/{icao}")
    public ResponseEntity<AirportResponse> findByIcao(@PathVariable String icao, HttpServletRequest request) {
        rateLimiter.check(request.getRemoteAddr());
        var airport = airportService.findByIcao(icao);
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

        private static AirportResponse from(Airport airport) {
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
