# Aviation API Wrapper

A Spring Boot service that looks up airports by ICAO code using [Aviation Weather](https://aviationweather.gov/data/api/). During an outage, the service can still return cached airport data up to **7 days** old.

## Highlights

| Feature | Benefit |
| --- | --- |
| Shared Redis cache | For 24 hours after a successful lookup, every replica can serve repeat requests without calling Aviation Weather again. |
| [Cache stampede protection](#concurrent-lookups) | Overlapping requests for the same ICAO share one lookup per instance, including retries. |
| [Circuit breaker](#resilience) | Slow responses can open the circuit even when they succeed, so later requests can use cached data immediately. |
| Negative caching | A confirmed missing airport returns `404` for one hour without further provider calls. |
| Distributed rate limiting | Replicas share two budgets in Redis — 60 requests per minute per client IP and 90 outbound attempts per rolling minute across all clients. |
| [Micrometer metrics](#observability) | Track cache hits, misses, fallbacks and shared lookups. |
| [GitHub Actions](.github/workflows/ci.yml) | Every push and pull request runs the Java 25 build and tests, including integration tests with Redis. |

## Quick start

Requires Java 25 and Docker Compose.

```bash
docker compose up -d redis
./gradlew bootRun
```

### Local endpoints

| Request | Metrics |
| --- | --- |
| [GET /api/v1/airports/KMCI](http://localhost:8080/api/v1/airports/KMCI) | [Cache hits](http://localhost:8080/actuator/metrics/airport.cache.lookups?tag=result:hit) · [Cache misses](http://localhost:8080/actuator/metrics/airport.cache.lookups?tag=result:miss) |
| [GET /api/v1/airports/QQQQ](http://localhost:8080/api/v1/airports/QQQQ) | [Negative hits](http://localhost:8080/actuator/metrics/airport.cache.lookups?tag=result:negative) · [Negative writes](http://localhost:8080/actuator/metrics/airport.cache.negative.writes) |

[Health](http://localhost:8080/actuator/health) · [Outbound permits](http://localhost:8080/actuator/metrics/airport.outbound.permits?tag=result:allowed) · [All metrics](http://localhost:8080/actuator/metrics)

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
| 503 | `AIRPORT_DATA_UNAVAILABLE` | Provider unavailable or outbound permit denied, with no usable cached entry. |

## Tests

Run the suite with Docker running.

```bash
./gradlew test
```

Testcontainers starts Redis. MockWebServer simulates Aviation Weather, so tests never call the public API.

## Architecture and trade-offs

The assignment has one use case, so the package structure is deliberately simple. `web` handles HTTP and `service` coordinates lookups. The `client` and `cache` packages implement `AirportDataProvider` and `AirportCache`, keeping integrations replaceable without extra layers.

### Concurrent lookups

**Redis shares results across replicas. Each JVM coordinates work in progress.**

[AirportLookupCoordinator](src/main/java/io/github/rafaeltavares91/aviationapi/service/AirportLookupCoordinator.java) uses `ConcurrentHashMap.putIfAbsent` to register a `CompletableFuture` per ICAO. The first caller for `KMCI` checks Redis and fetches fresh data if needed. Other `KMCI` requests await the same result or failure while `KJFK` proceeds independently. Completion removes the entry.

This singleflight approach avoids distributed locks. On a cold cache, three replicas can still start three independent lookups for the same airport. All three draw from the same outbound budget.

### Resilience

- **Cache.** Airport metadata changes infrequently. After 24 hours, the next request triggers a refresh. The 7-day fallback window includes those first 24 hours.
- **Timeouts and retries.** Each attempt has a 2s connect timeout and a 3s read timeout. Connection failures, timeouts and HTTP 5xx get one retry after 200ms. Upstream 429 responses are never retried.
- **Circuit breaker.** Resilience4j evaluates the last 10 attempts once it has at least 5. The circuit opens if at least half fail or at least half exceed 2s. After 30s, up to 3 probes check for recovery.
- **Missing airports.** Only HTTP 204 or HTTP 200 with an empty list replaces an older entry with a one-hour negative result. After expiry, the next request checks again. Timeouts, malformed responses and HTTP errors never populate the negative cache.

### Rate limits

The inbound quota uses a fixed window per IP. Behind a proxy, configure trusted forwarding to avoid sharing one quota.

[Aviation Weather limits requests to 100 per minute](https://aviationweather.gov/data/api/). We reserve headroom by allowing 90 attempts per rolling 60 seconds. An atomic Redis script uses server time to reserve a permit before each HTTP attempt, including retries. Cache hits and open circuits consume no permits.

If the inbound check fails, processing continues. If Redis cannot confirm an outbound permit or the budget is exhausted, the service skips the call and uses retained data or returns `503`. A full Redis outage therefore prevents live lookups. Local denials do not count as provider failures.

Set `AVIATION_API_REQUESTS_PER_MINUTE` (1–100) and `AVIATION_CACHE_NEGATIVE_TTL` (default `1h`) in the environment. See [application.yaml](src/main/resources/application.yaml) for all defaults.

## Observability

Actuator exposes `/actuator/health` and per-instance counters under `/actuator/metrics`.

| Metric | What it counts |
| --- | --- |
| `airport.cache.lookups` | `result=hit`, `negative` or `miss`. Stale entries count as misses. |
| `airport.cache.negative.writes` | Confirmed absences successfully cached. |
| `airport.cache.fallbacks` | Stale results served after a failed or blocked refresh. |
| `airport.lookups.shared` | Requests joining an existing lookup. |
| `airport.outbound.permits` | `result=allowed`, `rejected` (quota exhausted) or `unavailable` (Redis check failed). |

## AI assistance

I designed the architecture with resilience, scalability, extensibility, and observability in mind. This includes circuit breakers, fallback strategies, shared caching, replaceable providers, and metrics using Micrometer.

I used AI tools to support the implementation, while making the architectural and design decisions myself.
