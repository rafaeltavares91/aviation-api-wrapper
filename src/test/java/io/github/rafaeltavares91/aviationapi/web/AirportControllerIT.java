package io.github.rafaeltavares91.aviationapi.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.rafaeltavares91.aviationapi.service.domain.Airport;
import io.github.rafaeltavares91.aviationapi.service.domain.IcaoCode;
import io.github.rafaeltavares91.aviationapi.service.port.AirportCache;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.QueueDispatcher;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = "aviation.rate-limit.requests=2")
@AutoConfigureMockMvc
class AirportControllerIT {
    private static final String ENDPOINT = "/api/v1/airports/KMCI";
    private static final String CACHE_KEY = "aviation:airports:v2:KMCI";
    private static final MockWebServer upstream = new MockWebServer();
    private static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private AirportCache cache;

    @Autowired
    private CircuitBreaker circuitBreaker;

    private int initialRequests;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        redis.start();
        registry.add("aviation.api.base-url", () -> upstream.url("/").toString());
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @BeforeEach
    void resetDependencies() {
        redisTemplate.delete(CACHE_KEY);
        redisTemplate.delete("aviation:rate:127.0.0.1");
        redisTemplate.delete("aviation:rate:192.0.2.1");
        circuitBreaker.reset();
        var dispatcher = new QueueDispatcher();
        dispatcher.setFailFast(true);
        upstream.setDispatcher(dispatcher);
        initialRequests = upstream.getRequestCount();
    }

    @AfterAll
    static void stopDependencies() throws IOException {
        upstream.shutdown();
        redis.stop();
    }

    @Test
    void limitsRequestsPerAddressAndAllowsANewWindowAfterExpiry() throws Exception {
        upstream.enqueue(airportResponse());
        mockMvc.perform(get(ENDPOINT)).andExpect(status().isOk());
        mockMvc.perform(get(ENDPOINT)).andExpect(status().isOk());

        var response = mockMvc.perform(get(ENDPOINT).header("X-Forwarded-For", "192.0.2.5"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"))
                .andReturn().getResponse();
        assertThat(Long.parseLong(response.getHeader("Retry-After"))).isBetween(1L, 60L);
        assertThat(redisTemplate.getExpire("aviation:rate:127.0.0.1")).isBetween(1L, 60L);

        mockMvc.perform(get(ENDPOINT).with(request -> {
            request.setRemoteAddr("192.0.2.1");
            return request;
        })).andExpect(status().isOk());
        redisTemplate.expire("aviation:rate:127.0.0.1", Duration.ZERO);
        mockMvc.perform(get(ENDPOINT)).andExpect(status().isOk());
        assertRequests(1);
    }

    @Test
    void allowsLookupsWhenRedisCannotUpdateTheRateCounter() throws Exception {
        redisTemplate.opsForValue().set("aviation:rate:127.0.0.1", "invalid counter");
        upstream.enqueue(airportResponse());

        mockMvc.perform(get(ENDPOINT)).andExpect(status().isOk());
        assertRequests(1);
    }

    @Test
    void opensCircuitOnSlowSuccessesAndSkipsUpstream() throws Exception {
        for (int i = 0; i < 3; i++) {
            circuitBreaker.onSuccess(2, TimeUnit.SECONDS);
        }
        circuitBreaker.onSuccess(2001, TimeUnit.MILLISECONDS);
        circuitBreaker.onSuccess(2001, TimeUnit.MILLISECONDS);
        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        circuitBreaker.onSuccess(2001, TimeUnit.MILLISECONDS);
        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        mockMvc.perform(get(ENDPOINT)).andExpect(status().isServiceUnavailable());
        assertRequests(0);
    }

    @Test
    void mapsProviderResponseAndServesSecondRequestFromRedis() throws Exception {
        upstream.enqueue(airportResponse());

        mockMvc.perform(get("/api/v1/airports/kmci"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao").value("KMCI"))
                .andExpect(jsonPath("$.iata").value("MCI"))
                .andExpect(jsonPath("$.name").value("Kansas City Intl"))
                .andExpect(jsonPath("$.state").value("MO"))
                .andExpect(jsonPath("$.country").value("US"))
                .andExpect(jsonPath("$.latitude").value(39.2976))
                .andExpect(jsonPath("$.longitude").value(-94.7139))
                .andExpect(jsonPath("$.elevationMeters").value(312));

        assertThat(redisTemplate.getExpire(CACHE_KEY, TimeUnit.SECONDS))
                .isBetween(Duration.ofDays(7).minusMinutes(1).toSeconds(), Duration.ofDays(7).toSeconds());
        mockMvc.perform(get(ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kansas City Intl"));

        assertRequests(1);
    }

    @Test
    void servesRetainedRedisEntryAfterBothAttemptsFail() throws Exception {
        var icao = IcaoCode.of("KMCI");
        var airport = new Airport(icao, "MCI", "Cached Kansas City Intl", "MO", "US", 39.2976, -94.7139, 312);
        cache.save(icao, airport, Instant.now().minus(Duration.ofDays(2)), Duration.ofDays(7));
        upstream.enqueue(new MockResponse().setResponseCode(503));
        upstream.enqueue(new MockResponse().setResponseCode(503));

        mockMvc.perform(get(ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cached Kansas City Intl"));

        assertRequests(2);
    }

    @Test
    void recoversOnSecondAttemptAfterTransientFailure() throws Exception {
        upstream.enqueue(new MockResponse().setResponseCode(502));
        upstream.enqueue(airportResponse());

        mockMvc.perform(get(ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao").value("KMCI"));

        assertRequests(2);
    }

    @Test
    void replacesCorruptRedisEntryWithProviderData() throws Exception {
        redisTemplate.opsForValue().set(CACHE_KEY, "invalid JSON");
        upstream.enqueue(airportResponse());

        mockMvc.perform(get(ENDPOINT)).andExpect(status().isOk());

        assertThat(cache.findByIcao(IcaoCode.of("KMCI")))
                .get().extracting(entry -> entry.airport().name()).isEqualTo("Kansas City Intl");
        assertRequests(1);
    }

    @Test
    void rejectsInvalidIcaoLocally() throws Exception {
        mockMvc.perform(get("/api/v1/airports/MCI"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ICAO"))
                .andExpect(jsonPath("$.message").isNotEmpty());

        assertRequests(0);
    }

    @Test
    void returnsNotFoundForEmptyResults() throws Exception {
        upstream.enqueue(new MockResponse().addHeader("Content-Type", "application/json").setBody("[]"));

        mockMvc.perform(get(ENDPOINT))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AIRPORT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").isNotEmpty());

        assertRequests(1);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
    }

    @Test
    void reportsUnavailableWithoutRetryWhenRateLimited() throws Exception {
        upstream.enqueue(new MockResponse().setResponseCode(429));

        mockMvc.perform(get(ENDPOINT))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AIRPORT_DATA_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").isNotEmpty());

        assertRequests(1);
    }

    private void assertRequests(int expected) throws InterruptedException {
        assertThat(upstream.getRequestCount() - initialRequests).isEqualTo(expected);
        for (int i = 0; i < expected; i++) {
            var request = upstream.takeRequest(1, TimeUnit.SECONDS);
            assertThat(request).isNotNull();
            assertThat(request.getPath()).isEqualTo("/airport?ids=KMCI&format=json");
            assertThat(request.getHeader("User-Agent")).isEqualTo("aviation-api-wrapper/1.0");
        }
    }

    private MockResponse airportResponse() {
        return new MockResponse().addHeader("Content-Type", "application/json").setBody("""
                [{"icaoId":"KMCI","iataId":"MCI","name":"Kansas City Intl","state":"MO",
                  "country":"US","lat":39.2976,"lon":-94.7139,"elev":312}]
                """);
    }
}
