package io.github.rafaeltavares91.aviationapi.config;

import io.github.rafaeltavares91.aviationapi.client.AviationWeatherClient;
import io.github.rafaeltavares91.aviationapi.client.OutboundRateLimiter;
import io.github.rafaeltavares91.aviationapi.client.ResilientAirportProvider;
import io.github.rafaeltavares91.aviationapi.config.properties.AviationApiProperties;
import io.github.rafaeltavares91.aviationapi.service.port.AirportProvider;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AviationWeatherConfiguration {

    @Bean
    RestClient aviationWeatherRestClient(AviationApiProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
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
            AviationWeatherClient client, CircuitBreaker circuitBreaker, Retry retry, OutboundRateLimiter limiter) {
        return new ResilientAirportProvider(client, circuitBreaker, retry, limiter);
    }
}
