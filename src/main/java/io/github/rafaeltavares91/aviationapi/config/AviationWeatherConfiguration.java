package io.github.rafaeltavares91.aviationapi.config;

import io.github.rafaeltavares91.aviationapi.client.AviationWeatherClient;
import io.github.rafaeltavares91.aviationapi.client.AviationWeatherRateLimiter;
import io.github.rafaeltavares91.aviationapi.client.AviationWeatherProvider;
import io.github.rafaeltavares91.aviationapi.config.properties.AviationWeatherProperties;
import io.github.rafaeltavares91.aviationapi.service.port.AirportDataProvider;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AviationWeatherConfiguration {

    @Bean
    RestClient aviationWeatherRestClient(AviationWeatherProperties properties) {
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
    AirportDataProvider airportDataProvider(
            AviationWeatherClient client, CircuitBreaker circuitBreaker, Retry retry, AviationWeatherRateLimiter limiter) {
        return new AviationWeatherProvider(client, circuitBreaker, retry, limiter);
    }
}
