package io.github.rafaeltavares91.aviationapi.adapter.out.aviationweather;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aviation.api")
public record AviationApiProperties(String baseUrl, String userAgent) {}
