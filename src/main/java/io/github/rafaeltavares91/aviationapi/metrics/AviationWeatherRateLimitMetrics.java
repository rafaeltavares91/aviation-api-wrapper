package io.github.rafaeltavares91.aviationapi.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public final class AviationWeatherRateLimitMetrics {
    private static final String PERMITS = "airport.outbound.permits";

    private final Counter allowed;
    private final Counter rejected;
    private final Counter unavailable;

    public AviationWeatherRateLimitMetrics(MeterRegistry registry) {
        allowed = registry.counter(PERMITS, "result", "allowed");
        rejected = registry.counter(PERMITS, "result", "rejected");
        unavailable = registry.counter(PERMITS, "result", "unavailable");
    }

    public void recordAllowed() {
        allowed.increment();
    }

    public void recordRejected() {
        rejected.increment();
    }

    public void recordUnavailable() {
        unavailable.increment();
    }
}
