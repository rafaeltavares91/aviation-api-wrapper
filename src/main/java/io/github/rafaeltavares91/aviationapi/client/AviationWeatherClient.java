package io.github.rafaeltavares91.aviationapi.client;

import io.github.rafaeltavares91.aviationapi.client.dto.AviationWeatherAirportResponse;
import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import java.util.List;
import java.util.Optional;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

public final class AviationWeatherClient {
    private static final ParameterizedTypeReference<List<AviationWeatherAirportResponse>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public AviationWeatherClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public Optional<Airport> fetchByIcao(IcaoCode icao) {
        try {
            List<AviationWeatherAirportResponse> airports = restClient.get()
                    .uri("/airport?ids={icao}&format=json", icao.value())
                    .retrieve()
                    .body(RESPONSE_TYPE);

            if (airports == null || airports.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(toAirport(icao, airports.getFirst()));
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

    private Airport toAirport(IcaoCode requestedIcao, AviationWeatherAirportResponse result) {
        try {
            String responseIcaoValue = string(result.icaoId());
            IcaoCode responseIcao = IcaoCode.of(
                    responseIcaoValue == null ? requestedIcao.value() : responseIcaoValue);
            return new Airport(
                    responseIcao,
                    string(result.iataId()),
                    string(result.name()),
                    string(result.state()),
                    string(result.country()),
                    decimal(result.lat()),
                    decimal(result.lon()),
                    integer(result.elev()));
        } catch (RuntimeException exception) {
            throw new AirportProviderException("Aviation Weather returned invalid airport data", false, exception);
        }
    }

    private String string(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    private Double decimal(Number value) {
        return value == null ? null : value.doubleValue();
    }

    private Integer integer(Number value) {
        return value == null ? null : value.intValue();
    }
}
