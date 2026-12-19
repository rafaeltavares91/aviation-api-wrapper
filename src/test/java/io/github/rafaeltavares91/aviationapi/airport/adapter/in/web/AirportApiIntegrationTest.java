package io.github.rafaeltavares91.aviationapi.airport.adapter.in.web;

import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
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

@SpringBootTest
@AutoConfigureMockMvc
class AirportApiIntegrationTest {
    private static final MockWebServer upstream = startUpstream();
    private static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    static {
        redis.start();
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("aviation.api.base-url", () -> upstream.url("/").toString());
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @BeforeEach
    void clearRedisKey() {
        redisTemplate.delete("aviation:airports:KMCI");
    }

    @AfterAll
    static void stopUpstream() throws IOException {
        upstream.shutdown();
        redis.stop();
    }

    @Test
    void mapsProviderResponseAndServesSecondRequestFromRedisCache() throws Exception {
        upstream.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""
                        [{"icaoId":"KMCI","iataId":"MCI","name":"Kansas City Intl","state":"MO","country":"US","lat":39.2976,"lon":-94.7139,"elev":312}]
                        """));

        mockMvc.perform(get("/api/v1/airports/KMCI"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao", equalTo("KMCI")))
                .andExpect(jsonPath("$.iata", equalTo("MCI")))
                .andExpect(jsonPath("$.name", equalTo("Kansas City Intl")))
                .andExpect(jsonPath("$.country", equalTo("US")))
                .andExpect(jsonPath("$.elevationMeters", equalTo(312)));

        mockMvc.perform(get("/api/v1/airports/KMCI"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao", equalTo("KMCI")));

        okhttp3.mockwebserver.RecordedRequest request = upstream.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("/airport?ids=KMCI&format=json", request.getPath());
        assertEquals("aviation-api-wrapper/1.0", request.getHeader("User-Agent"));
        assertNull(upstream.takeRequest(200, TimeUnit.MILLISECONDS));
    }

    @Test
    void servesRetainedRedisEntryWhenProviderFails() throws Exception {
        redisTemplate.opsForHash().putAll("aviation:airports:KMCI", Map.of(
                "icao", "KMCI",
                "iata", "MCI",
                "name", "Cached Kansas City Intl",
                "state", "MO",
                "country", "US",
                "latitude", "39.2976",
                "longitude", "-94.7139",
                "elevationMeters", "312",
                "fetchedAt", Instant.now().minus(Duration.ofDays(2)).toString()));
        redisTemplate.expire("aviation:airports:KMCI", Duration.ofDays(7));
        upstream.enqueue(new MockResponse().setResponseCode(503));
        upstream.enqueue(new MockResponse().setResponseCode(503));

        mockMvc.perform(get("/api/v1/airports/KMCI"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", equalTo("Cached Kansas City Intl")));

        assertNotNull(upstream.takeRequest(2, TimeUnit.SECONDS));
        assertNotNull(upstream.takeRequest(2, TimeUnit.SECONDS));
        assertNull(upstream.takeRequest(200, TimeUnit.MILLISECONDS));
    }

    private static MockWebServer startUpstream() {
        MockWebServer server = new MockWebServer();
        try {
            server.start();
            return server;
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}
