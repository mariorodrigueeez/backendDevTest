# Similar products

Spring Boot application that implements [the agreed contract](../similarProducts.yaml): `GET /product/{productId}/similar` returns the details of the similar products, ordered by similarity.

## Run

Requires Java 25. From this folder, with the mocks already started:

```
./mvnw spring-boot:run
```

Run the tests with `./mvnw test`. They do not need Docker.

> On macOS, port 5000 may be taken by AirPlay Receiver. It can be turned off in System Settings.

## Architecture

A simple layered design in two packages: `api` (routes and error responses) and `product` (logic, cache and HTTP access).

1. `SimilarProductsController` receives the request.
2. `SimilarProductsService` gets the similar ids, requests all the details in parallel and keeps the original order.
3. `ProductCatalog` caches results, refreshes them in the background and merges concurrent lookups of the same id into a single HTTP call.
4. `ProductApiClient` makes the HTTP calls, with timeouts.

A hexagonal architecture would isolate the logic further, but it adds interfaces and mapping that a single endpoint does not need yet. If the service grew, the first step would be an interface in front of `ProductCatalog`.

## Behaviour

| Situation | Response |
|---|---|
| A similar product is missing, fails or is too slow | `200` without that product |
| The requested product does not exist | `404` |
| The similar ids cannot be obtained | `502` |

## Decisions

| Decision | Reason | Alternative considered |
|---|---|---|
| Partial responses | The contract does not cover unavailable details. Showing fewer products is better than showing none | Failing the whole request |
| Details requested in parallel | The response takes as long as the slowest product, not the sum of all | Sequential calls |
| Virtual threads | Many concurrent waits with simple blocking code | WebFlux, harder to read and debug |
| 2 s read timeout | Limits how long a slow product delays the response. Slower products are never shown | Waiting for every product |
| 10 s in-memory cache | Avoids repeating the same calls. Price and availability can be out of date for that long | Redis, unnecessary for a single instance |
| Background refresh after 5 s | Requests for products in use do not wait for the APIs again: they get the cached value while it is renewed | Plain expiry, which made every request wait up to 2 s each time an entry expired |
| Unavailable products are cached too | They do not delay every request, and the failing service is not flooded | A circuit breaker, with an extra library and more configuration |

Timeouts and cache settings are in [application.yaml](src/main/resources/application.yaml).

## Tests

The integration tests run the whole application against a local HTTP server that simulates the existing APIs. They cover ordering, empty results, missing, failing and slow products, parallel requests, caching and background refresh.

## Load test results

Official k6 script, 200 virtual users, everything running on one laptop. All 17,626 requests returned `200`.

| Scenario | Median | p95 |
|---|---|---|
| normal | 8 ms | 130 ms |
| notFound | 11 ms | 40 ms |
| error | 12 ms | 45 ms |
| slow | 30 ms | 2.0 s |
| verySlow | 35 ms | 2.0 s |

In the slow scenarios only the first request of each of the 200 users waits, because the cache is still empty.

## Before going to production

- Metrics and alerts, including how many products are left out.
- A limit on concurrent calls to the existing APIs.
- A shared cache if there are several instances.
- A circuit breaker for the similar ids call, whose errors are not cached.
