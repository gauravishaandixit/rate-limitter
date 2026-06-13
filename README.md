# Distributed Rate Limiter

Spring Boot service with Redis-backed distributed rate limiting by default, plus an optional in-memory backend for runs that do not need Redis. With Redis, every app instance shares the same counters, so limits are enforced across nodes instead of per JVM.

## Run

Start Redis for the default `redis` backend:

```bash
docker compose up -d redis
```

Start the app:

```bash
./mvnw spring-boot:run
```

The limited endpoint allows 5 requests per client per minute by default:

```bash
curl -i http://localhost:8080/api/limited
```

The unlimited endpoint is not behind the filter:

```bash
curl -i http://localhost:8080/api/unlimited
```

To prove the limiter is distributed, run a second app instance on another port while both instances use the same Redis container:

```bash
SERVER_PORT=8081 ./mvnw spring-boot:run
```

Then alternate requests between `http://localhost:8080/api/limited` and `http://localhost:8081/api/limited`. The shared Redis counter will exhaust after 5 total requests in the configured window.

## Configuration

```yaml
rate-limiter:
  enabled: true
  backend: redis
  algorithm: fixed-window
  limit: 5
  window: 1m
  burst-capacity: 5
  client-id-header: ""
  user-plan-header: X-User-Plan
  default-user-plan: free
  plans:
    free:
      limit: 5
      window: 1m
      burst-capacity: 5
    premium:
      limit: 50
      window: 1m
      burst-capacity: 50
  allow-on-redis-failure: false
  included-paths:
    - /api/limited
```

By default, the client identity is the remote address. Set `rate-limiter.client-id-header` to a trusted header such as `X-Api-Key` when requests pass through an API gateway.

User plans are resolved from `rate-limiter.user-plan-header`. Missing or unknown values fall back to `rate-limiter.default-user-plan`.

```bash
curl -i -H 'X-User-Plan: free' http://localhost:8080/api/limited
curl -i -H 'X-User-Plan: premium' http://localhost:8080/api/limited
```

Set `rate-limiter.backend` to choose where algorithm state is stored:

| Backend | Config value | Notes |
| --- | --- | --- |
| Redis | `redis` | Default. Shared state across app instances. |
| In memory | `in-memory` | Per-JVM state only. Useful for local runs and single-instance deployments without Redis. |

Example without Redis:

```yaml
rate-limiter:
  backend: in-memory
```

## Package Structure

```text
ratelimit/
  config/       Spring configuration properties
  controller/   Demo API endpoints
  factory/      Strategy selection
    inmemory/   In-memory strategy selection
    redis/      Redis strategy selection
  filter/       Servlet filter integration
  model/        Domain enums, requests, policies, and decisions
  service/      Rate limiter abstraction
    impl/       Redis and in-memory service implementations
  strategy/     Algorithm contract
    inmemory/   In-memory Java algorithm implementations
    redis/      Redis Lua algorithm implementations
```

## Algorithms

Set `rate-limiter.algorithm` to one of:

| Algorithm | Config value | Redis structure | Notes |
| --- | --- | --- | --- |
| Fixed window | `fixed-window` | Counter with TTL | Fastest and cheapest, but allows bursts at window boundaries. |
| Sliding window log | `sliding-window-log` | Sorted set | Most precise sliding-window behavior, with higher Redis memory usage. |
| Sliding window counter | `sliding-window-counter` | Hash | Approximate sliding window with low memory usage. |
| Token bucket | `token-bucket` | Hash | Allows bursts up to `burst-capacity` and refills at `limit / window`. |
| Leaky bucket | `leaky-bucket` | Hash | Smooths traffic by draining at `limit / window` with a queue size of `burst-capacity`. |

Example:

```yaml
rate-limiter:
  backend: redis
  algorithm: token-bucket
  limit: 10
  window: 1s
  burst-capacity: 20
```

Plans can also override the algorithm independently:

```yaml
rate-limiter:
  plans:
    free:
      algorithm: fixed-window
      limit: 5
      window: 1m
      burst-capacity: 5
    premium:
      algorithm: token-bucket
      limit: 100
      window: 1m
      burst-capacity: 200
```
