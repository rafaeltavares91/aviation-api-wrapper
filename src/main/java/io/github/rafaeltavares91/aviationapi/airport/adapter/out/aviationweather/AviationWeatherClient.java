package io.github.rafaeltavares91.aviationapi.airport.adapter.out.aviationweather;

import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportProvider;
import io.github.rafaeltavares91.aviationapi.airport.application.port.out.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.airport.domain.Airport;
import io.github.rafaeltavares91.aviationapi.airport.domain.IcaoCode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

public final class AviationWeatherClient implements AirportProvider {
    private static final ParameterizedTypeReference<List<Map<String, Object>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public AviationWeatherClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Optional<Airport> findByIcao(IcaoCode icao) {
        try {
            ResponseEntity<List<Map<String, Object>>> response = restClient.get()
                    .uri("/airport?ids={icao}&format=json", icao.value())
                    .retrieve()
                    .toEntity(RESPONSE_TYPE);

            List<Map<String, Object>> airports = response.getBody();
            if (airports == null || airports.isEmpty()) {
                return Optional.empty();
            }
            return airports.stream().findFirst().map(result -> toAirport(icao, result));
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            boolean retryable = exception.getStatusCode().is5xxServerError();
            throw new AirportProviderException("Aviation Weather returned HTTP " + status, retryable, exception);
        } catch (ResourceAccessException exception) {
            throw new AirportProviderException("Aviation Weather request timed out or could not connect", true, exception);
        } catch (RestClientException exception) {
            throw new AirportProviderException("Aviation Weather returned an unreadable response", false, exception);
        }
    }

    private Airport toAirport(IcaoCode requestedIcao, Map<String, Object> result) {
        try {
            String responseIcaoValue = string(result.get("icaoId"));
            IcaoCode responseIcao = IcaoCode.of(
                    responseIcaoValue == null ? requestedIcao.value() : responseIcaoValue);
            return new Airport(
                    responseIcao,
                    string(result.get("iataId")),
                    string(result.get("name")),
                    string(result.get("state")),
                    string(result.get("country")),
                    decimal(result.get("lat")),
                    decimal(result.get("lon")),
                    integer(result.get("elev")));
        } catch (RuntimeException exception) {
            throw new AirportProviderException("Aviation Weather returned invalid airport data", false, exception);
        }
    }

    private String string(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private Double decimal(Object value) {
        return value instanceof Number number ? number.doubleValue() : null;
    }

    private Integer integer(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }
}
