# Aviation API Wrapper

Spring Boot service that looks up airport details by ICAO code using the Aviation Weather public API.

## Requirements

- Java 21+
- Docker Compose

## Run locally

Start Redis:

```bash
docker compose up -d redis
```

Run the Spring application on the host:

```bash
./gradlew bootRun
```

The default endpoint is `http://localhost:8080/api/v1/airports/KMCI`. Redis defaults to `localhost:6379`. Set `REDIS_HOST`, `REDIS_PORT`, `SERVER_PORT`, `AVIATION_API_BASE_URL`, or `AVIATION_API_USER_AGENT` to override local settings.

Stop Redis with `docker compose down`.

### Cache and HTTP settings

| Property | Environment variable | Default |
| --- | --- | --- |
| `aviation.cache.fresh-for` | `AVIATION_CACHE_FRESH_FOR` | `24h` |
| `aviation.cache.retain-for` | `AVIATION_CACHE_RETAIN_FOR` | `7d` |
| `aviation.api.connect-timeout` | `AVIATION_API_CONNECT_TIMEOUT` | `2s` |
| `aviation.api.read-timeout` | `AVIATION_API_READ_TIMEOUT` | `3s` |

Retention includes the fresh period. The application rejects negative freshness, retention shorter than freshness, and retention or HTTP timeouts below 1 ms.

## API

`GET /api/v1/airports/{icao}` returns airport metadata:

```json
{
  "icao": "KMCI",
  "iata": "MCI",
  "name": "Kansas City Intl",
  "state": "MO",
  "country": "US",
  "latitude": 39.2976,
  "longitude": -94.7139,
  "elevationMeters": 312
}
```

ICAO values are four letters and are normalized to uppercase. Invalid codes return `400`, missing airports return `404`, and upstream failures without a usable cache entry return `503`. The service maps provider HTTP 204 responses to an airport not found result.

## Architecture and resilience

The `web` package exposes the HTTP API. `AirportService` coordinates lookups through the `AirportProvider` and `AirportCache` interfaces in `service.port`. The `client` package handles Aviation Weather requests and resilience, and `cache` implements Redis storage. Spring binds HTTP and cache settings to separate records in `config.properties`.

The service caches airport responses for 24 hours as fresh data and retains them for up to 7 days for fallback. When provider calls fail or the circuit is open, a retained entry is returned; without one, the API returns `503`. The upstream adapter uses a 2-second connection timeout, 3-second read timeout, and a custom User-Agent. Resilience4j retries a transient timeout, connection, or 5xx failure once; it does not retry a 429. The circuit opens after at least 5 calls in a 10-call window with a 50% failure rate, waits 30 seconds, then allows 3 half-open probes.

Health and readiness probes are available under `/actuator/health`. JVM and circuit-breaker metrics are exposed under `/actuator/metrics`.

## Tests

```bash
./gradlew test
```

The unit tests run without external services. Integration tests use Testcontainers to start Redis and an in-process mock HTTP server for the upstream API, so Docker must be available.

## Assumptions

- Airport data is sufficiently stable for a 24-hour fresh cache and a 7-day fallback window.
- Redis is the only local infrastructure dependency; the Spring application runs on the host.
- No authentication, frontend, or airport operations beyond ICAO lookup are in scope.

## AI assistance

AI tools were used to help plan the architecture and generate an initial implementation. The code and design decisions were reviewed and adapted for this project.
