# Aviation API Wrapper

A Spring Boot service that looks up airports by ICAO code using [Aviation Weather](https://aviationweather.gov/data/api/). **One successful lookup can serve all replicas for 24 hours.** During an outage, the service can still return airport data up to 7 days old.

## Highlights

| Feature | Benefit |
| --- | --- |
| [Cache stampede protection](#concurrent-lookups) | Overlapping requests for the same ICAO share one lookup per instance, including retries. |
| [Circuit breaker](#resilience) | Slow responses can open the circuit even when they succeed, so later requests can use cached data immediately. |
| Distributed rate limiting | Redis enforces a shared quota of 60 requests per minute per IP across replicas. |
| [Micrometer metrics](#observability) | Track cache hits, misses, fallbacks and shared lookups. |
| [GitHub Actions](.github/workflows/ci.yml) | Every push and pull request runs the Java 25 build and tests, including integration tests with Redis. |

## Quick start

Requires Java 25 and Docker Compose.

```bash
docker compose up -d redis
./gradlew bootRun
```

In another terminal, run the lookup twice, then check the [cache hit count](http://localhost:8080/actuator/metrics/airport.cache.lookups?tag=result:hit).

```bash
curl -i http://localhost:8080/api/v1/airports/kmci
```

Stop the application with Ctrl+C and Redis with `docker compose down`.

## API

`GET /api/v1/airports/{icao}` trims whitespace and normalizes the four-letter code to uppercase.

### Example response (200 OK)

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

### Errors

Each error includes a `code` and a human-readable `message`.

| HTTP | Code | Cause |
| --- | --- | --- |
| 400 | `INVALID_ICAO` | Invalid ICAO format. |
| 404 | `AIRPORT_NOT_FOUND` | Aviation Weather returned no match, even if an older entry exists. |
| 429 | `RATE_LIMIT_EXCEEDED` | IP quota exceeded. `Retry-After` indicates seconds to wait. |
| 503 | `AIRPORT_DATA_UNAVAILABLE` | Provider unavailable and no usable cached entry. |

## Tests

Run the suite with Docker running.

```bash
./gradlew test
```

Testcontainers starts Redis. MockWebServer simulates Aviation Weather, so tests never call the public API.

## Architecture and trade-offs

The assignment has one use case, so the package structure is deliberately simple. `web` handles HTTP and `service` coordinates lookups. The `client` and `cache` packages implement `AirportProvider` and `AirportCache`, keeping integrations replaceable without extra layers.

### Concurrent lookups

**Redis shares results across replicas. Each JVM coordinates work in progress.**

[AirportLookups](src/main/java/io/github/rafaeltavares91/aviationapi/service/AirportLookups.java) uses `ConcurrentHashMap.putIfAbsent` to register a `CompletableFuture` per ICAO. The first caller for `KMCI` checks Redis and fetches fresh data if needed. Other `KMCI` requests await the same result or failure while `KJFK` proceeds independently. Completion removes the entry.

This singleflight approach avoids distributed locks and works during Redis outages. On a cold cache, three replicas can still start three independent lookups for the same airport.

### Resilience

- **Cache.** Airport metadata changes infrequently. After 24 hours, the next request triggers a refresh. The 7-day fallback window includes those first 24 hours.
- **Timeouts and retries.** Each attempt has a 2s connect timeout and a 3s read timeout. Connection failures, timeouts and HTTP 5xx get one retry after 200ms. Upstream 429 responses are never retried.
- **Circuit breaker.** Resilience4j evaluates the last 10 attempts once it has at least 5. The circuit opens if at least half fail or at least half exceed 2s. After 30s, up to 3 probes check for recovery.
- **Rate limiting.** If Redis fails, live lookups continue without enforcement. Behind a proxy, configure trusted forwarding so clients do not share one IP quota.

See [application.yaml](src/main/resources/application.yaml) for configurable defaults.

## Observability

Actuator exposes `/actuator/health` and `/actuator/metrics`. A stale entry counts as a miss in `airport.cache.lookups`. Serving it after a failed refresh also increments `airport.cache.fallbacks`. Requests joining an existing lookup increment `airport.lookups.shared`.

## AI assistance

AI helped draft the architecture, code, tests and documentation. Generated code was reviewed and adapted.
