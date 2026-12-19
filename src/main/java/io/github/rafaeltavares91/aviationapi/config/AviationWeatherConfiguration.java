package io.github.rafaeltavares91.aviationapi.config;

import io.github.rafaeltavares91.aviationapi.adapter.out.aviationweather.AviationApiProperties;
import io.github.rafaeltavares91.aviationapi.adapter.out.aviationweather.AviationWeatherClient;
import io.github.rafaeltavares91.aviationapi.adapter.out.aviationweather.ResilientAirportProvider;
import io.github.rafaeltavares91.aviationapi.application.port.out.AirportProvider;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AviationWeatherConfiguration {

    @Bean
    RestClient aviationWeatherRestClient(AviationApiProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .defaultHeader("User-Agent", properties.userAgent())
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    AviationWeatherClient aviationWeatherClient(RestClient aviationWeatherRestClient) {
        return new AviationWeatherClient(aviationWeatherRestClient);
    }

    @Bean
    AirportProvider airportProvider(
            AviationWeatherClient client, CircuitBreaker circuitBreaker, Retry retry) {
        return new ResilientAirportProvider(client, circuitBreaker, retry);
    }
}
