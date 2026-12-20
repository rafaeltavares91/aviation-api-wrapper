# Aviation API Wrapper

A Spring Boot service that looks up airports by ICAO code. After a successful lookup, **repeat requests can skip Aviation Weather for 24 hours**. If the provider goes offline, the service can still return airport details cached up to **7 days** ago.

## Run locally

Use **Java 25** and Docker with Compose. Start Redis, then run the application with the Gradle wrapper.

```bash
docker compose up -d redis
./gradlew bootRun
```

In another terminal, try the same lookup twice. The first request populates Redis on a cache miss. The second reads from Redis.

```bash
curl -i http://localhost:8080/api/v1/airports/kmci
```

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

Stop the application with Ctrl+C and Redis with `docker compose down`.

## Lookup behavior

`GET /api/v1/airports/{icao}` accepts four letters, trims whitespace and normalizes the code to uppercase. Errors include a machine-readable `code` and a human-readable `message`.

| HTTP | Error code | When |
| --- | --- | --- |
| 400 | `INVALID_ICAO` | Invalid input is rejected before looking up airport data. |
| 429 | `RATE_LIMIT_EXCEEDED` | The client exceeded 60 requests per minute. `Retry-After` gives the remaining seconds. |
| 404 | `AIRPORT_NOT_FOUND` | Aviation Weather returns no match, even if an older entry exists. |
| 503 | `AIRPORT_DATA_UNAVAILABLE` | The provider fails or the circuit is open and no usable cached entry exists. |

## Design decisions

- **Shared cache.** Airport metadata changes infrequently, so replicas share Redis entries. Within each instance, simultaneous requests for the same ICAO share one lookup, including retries and fallback.
- **Rate limiting.** Redis tracks a fixed window per client IP across replicas. If Redis fails, live lookups continue without enforcement. Behind a proxy, configure trusted forwarding so clients do not share the proxy's quota.
- **Timeouts and retries.** Each attempt has a 2s connection timeout and a 3s read timeout. Resilience4j retries connection failures, timeouts and HTTP 5xx once after 200ms. HTTP 429 is never retried.
- **Circuit breaker.** After at least 5 attempts, the circuit opens if 50% fail or 50% exceed 2s in the last 10 attempts. Requests can immediately use cached data. After 30s, up to 3 probes check for recovery.
- **Replaceable integrations.** `AirportService` depends on `AirportProvider` and `AirportCache`. A new provider can implement the same interface without changing the controller or cache policy.

See [application.yaml](src/main/resources/application.yaml) for overrides. Actuator exposes `/actuator/health` and `/actuator/metrics`. Track `airport.cache.lookups` (hit or miss), `airport.cache.fallbacks` and `airport.lookups.shared`. A stale entry counts as a miss before any fallback.

## Tests

```bash
./gradlew test
```

Integration tests use Testcontainers for Redis and MockWebServer for Aviation Weather. Only Docker needs to be running. [GitHub Actions](.github/workflows/ci.yml) builds and tests every push and pull request on Java 25.

## AI assistance

AI assisted with architecture planning, implementation, refactoring, tests and documentation. Generated code was reviewed and adapted during development.
