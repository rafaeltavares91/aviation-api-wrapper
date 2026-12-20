# Aviation API Wrapper

Spring Boot airport lookup by ICAO code. **One Aviation Weather lookup can serve every replica for 24 hours.**

## Highlights

| Feature | Benefit |
| --- | --- |
| Shared Redis cache | Airport metadata changes infrequently, so replicas refresh it on demand after 24 hours. |
| Cache stampede protection | 20 overlapping requests for `KMCI` share one lookup per instance, including retries. |
| Slow call detection | The circuit opens if at least 50% of attempts exceed 2s or at least 50% fail. |
| Outage fallback | An open circuit skips Aviation Weather and serves cached data up to 7 days old when available. |
| Distributed rate limiting | Redis enforces 60 requests per minute per IP across replicas. |
| Micrometer metrics | Track cache hits, misses, fallbacks and shared lookups. |
| Replaceable provider | Implement `AirportProvider` without changing the controller or cache policy. |

## Run locally

Requires Java 25 and Docker Compose.

```bash
docker compose up -d redis
./gradlew bootRun
```

Try the same lookup twice in another terminal.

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

Check the [cache hit count](http://localhost:8080/actuator/metrics/airport.cache.lookups?tag=result:hit). Stop the service with Ctrl+C and Redis with `docker compose down`.

## Lookup behavior

`GET /api/v1/airports/{icao}` accepts four letters, trims whitespace and normalizes the code to uppercase. Errors include `code` and `message`.

| HTTP | Error code | When |
| --- | --- | --- |
| 400 | `INVALID_ICAO` | Invalid ICAO format. |
| 429 | `RATE_LIMIT_EXCEEDED` | Local quota exceeded. `Retry-After` is in seconds. |
| 404 | `AIRPORT_NOT_FOUND` | Aviation Weather returns no match, even if an older entry exists. |
| 503 | `AIRPORT_DATA_UNAVAILABLE` | Provider unavailable and no usable fallback. |

## Operating defaults

- **Resilience4j** evaluates the last 10 attempts after at least 5 calls. After 30 seconds open, the circuit allows up to 3 recovery probes.
- **HTTP** uses a 2s connect timeout and a 3s read timeout. Connection failures, timeouts and 5xx responses get one retry after 200ms. Upstream 429 responses are never retried.
- **Redis** tracks fixed windows per IP. If Redis fails, live lookups continue without rate enforcement. Behind a proxy, configure trusted forwarding to avoid sharing one quota.

See [application.yaml](src/main/resources/application.yaml) for overrides. Actuator exposes `/actuator/health` and `/actuator/metrics`. Cache counters are `airport.cache.lookups` (hit or miss), `airport.cache.fallbacks` and `airport.lookups.shared`. A stale entry counts as a miss before fallback.

## Tests

```bash
./gradlew test
```

Integration tests use Testcontainers for Redis and MockWebServer for Aviation Weather. Docker is required. No live provider calls are made.

## AI assistance

AI helped draft the architecture, code, tests and documentation. Generated code was reviewed and adapted.
