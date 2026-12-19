package io.github.rafaeltavares91.aviationapi.config;

import io.github.rafaeltavares91.aviationapi.application.AirportService;
import io.github.rafaeltavares91.aviationapi.application.port.in.AirportLookup;
import io.github.rafaeltavares91.aviationapi.application.port.out.AirportCache;
import io.github.rafaeltavares91.aviationapi.application.port.out.AirportProvider;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AirportServiceConfiguration {

    @Bean
    AirportLookup airportLookup(
            @Qualifier("airportProvider") AirportProvider provider, AirportCache cache, Clock clock) {
        return new AirportService(provider, cache, clock);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
