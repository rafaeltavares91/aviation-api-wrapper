package io.github.rafaeltavares91.aviationapi.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.rafaeltavares91.aviationapi.exception.AirportProviderException;
import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

class AviationWeatherClientTest {
    private static final IcaoCode ICAO = IcaoCode.of("KMCI");
    private MockRestServiceServer server;
    private AviationWeatherClient client;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder().baseUrl("https://weather.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AviationWeatherClient(builder.build());
    }

    @AfterEach
    void verifyRequest() {
        server.verify();
    }

    @Test
    void usesFirstResultAndDefaultsBlankIcaoToRequestedCode() {
        respondWith(withSuccess("""
                [
                  {"icaoId":" ", "iataId":"", "name":" Kansas City ", "lat":39, "lon":-94.7},
                  {"icaoId":"KJFK"}
                ]
                """, MediaType.APPLICATION_JSON));

        assertThat(client.fetchByIcao(ICAO))
                .contains(new Airport(ICAO, null, "Kansas City", null, null, 39.0, -94.7, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "[]"})
    void returnsEmptyForMissingBodyOrEmptyList(String body) {
        respondWith(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThat(client.fetchByIcao(ICAO)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "[{\"icaoId\":\"BAD\"}]"})
    void invalidResponsesAreNotRetryable(String body) {
        respondWith(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThat(fetchFailure().retryable()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"400, false", "429, false", "500, true", "503, true"})
    void classifiesHttpFailures(int status, boolean retryable) {
        respondWith(withStatus(HttpStatus.valueOf(status)));

        assertThat(fetchFailure().retryable()).isEqualTo(retryable);
    }

    @Test
    void timeoutsAreRetryable() {
        respondWith(withException(new SocketTimeoutException()));

        assertThat(fetchFailure().retryable()).isTrue();
    }

    private AirportProviderException fetchFailure() {
        return catchThrowableOfType(AirportProviderException.class, () -> client.fetchByIcao(ICAO));
    }

    private void respondWith(ResponseCreator response) {
        server.expect(requestTo("https://weather.test/airport?ids=KMCI&format=json")).andRespond(response);
    }
}
