package io.github.rafaeltavares91.aviationapi.client;

import io.github.rafaeltavares91.aviationapi.client.dto.AviationWeatherAirportResponse;
import io.github.rafaeltavares91.aviationapi.exception.AirportDataProviderException;
import io.github.rafaeltavares91.aviationapi.exception.InvalidIcaoCodeException;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import java.util.Optional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

public final class AviationWeatherClient {
    private final RestClient restClient;

    public AviationWeatherClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public Optional<Airport> fetchByIcao(IcaoCode icao) {
        try {
            var response = restClient.get()
                    .uri("/airport?ids={icao}&format=json", icao.value())
                    .retrieve()
                    .toEntity(AviationWeatherAirportResponse[].class);

            if (response.getStatusCode().value() == 204) {
                return Optional.empty();
            }
            var airports = response.getBody();
            if (response.getStatusCode().value() != 200 || airports == null) {
                throw new AirportDataProviderException("Unexpected Aviation Weather response", false);
            }
            if (airports.length == 0) {
                return Optional.empty();
            }
            if (airports[0] == null) {
                throw new AirportDataProviderException("Aviation Weather returned a null airport", false);
            }
            return Optional.of(airports[0].toAirport(icao));
        } catch (InvalidIcaoCodeException exception) {
            throw new AirportDataProviderException("Aviation Weather returned invalid airport data", false, exception);
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            boolean retryable = exception.getStatusCode().is5xxServerError();
            throw new AirportDataProviderException("Aviation Weather returned HTTP " + status, retryable, exception);
        } catch (ResourceAccessException exception) {
            throw new AirportDataProviderException("Aviation Weather request timed out or could not connect", true, exception);
        } catch (RestClientException exception) {
            throw new AirportDataProviderException("Aviation Weather returned an unreadable response", false, exception);
        }
    }
}
