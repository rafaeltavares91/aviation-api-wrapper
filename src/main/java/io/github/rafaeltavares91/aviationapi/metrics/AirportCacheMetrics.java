package io.github.rafaeltavares91.aviationapi.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public final class AirportCacheMetrics {
    private final Counter hits;
    private final Counter misses;
    private final Counter negativeHits;
    private final Counter negativeWrites;
    private final Counter fallbacks;

    public AirportCacheMetrics(MeterRegistry registry) {
        hits = registry.counter("airport.cache.lookups", "result", "hit");
        misses = registry.counter("airport.cache.lookups", "result", "miss");
        negativeHits = registry.counter("airport.cache.lookups", "result", "negative");
        negativeWrites = registry.counter("airport.cache.negative.writes");
        fallbacks = registry.counter("airport.cache.fallbacks");
    }

    public void recordHit() {
        hits.increment();
    }

    public void recordMiss() {
        misses.increment();
    }

    public void recordNegativeHit() {
        negativeHits.increment();
    }

    public void recordNegativeWrite() {
        negativeWrites.increment();
    }

    public void recordFallback() {
        fallbacks.increment();
    }
}
