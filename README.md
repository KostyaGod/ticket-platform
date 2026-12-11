# Ticket Platform

A training microservice platform for ticket sales. The project is built with Java 25 and Spring Boot and includes authentication, organizational and event infrastructure management, ticket sales, payments, waiting rooms, and a centralized API gateway.

## Features

- User registration and login with username or email.
- JWT sessions with access/refresh tokens and Redis-backed session storage.
- Roles and scoped access for organizations and venues.
- Cities, venues, halls, and seats.
- Events, sessions, and ticket generation.
- Seat reservations with TTL holds and Redis caches.
- Orders and asynchronous payment processing through RabbitMQ.
- Waiting room with Redis and admission tokens.
- WebSocket notifications for orders and reservations.
- REST API, OpenAPI/Swagger, and JWT integration in the gateway.
- Prometheus metrics for all services and Docker monitoring.
- PostgreSQL schemas, Flyway migrations, and Docker deployment.

## Architecture

```text
Client
  |
  v
Gateway :8080
  |-- /auth/**, /users/**, /sessions/**, /organizations/**
  |-- /cities/**, /venues/**, /halls/**, /seats/**
  |-- /events/**, /event/sessions/**
  |-- /tickets/**, /holds/**, /orders/**
  |-- /waiting-room/**
  `-- /ws/**  (WebSocket)
  |
  +--> Auth Service :8081
  +--> Infrastructure Service :8082
  +--> Event Service :8083
  +--> Order Service :8084
  +--> Waiting Room Service :8086

PostgreSQL
  |-- auth_db
  |-- infrastructure_db
  |-- event_db
  |-- order_db
  `-- payment_db

Redis :6379        RabbitMQ :5672 / :15672
  `-- sessions, holds, waiting room  |-- domain and payment events
                                      `--> Payment Service :8085
```

The Payment Service is not exposed externally through the gateway. It communicates with orders asynchronously through RabbitMQ.

## Modules

| Module | Purpose | Port |
|---|---|---:|
| `gateway-service` | Spring Cloud Gateway, JWT filtering, REST/WebSocket proxying, and combined Swagger UI | 8080 |
| `auth-service` | Users, organizations, scopes, roles, sessions, JWT, and staff access | 8081 |
| `infrastructure-service` | Cities, venues, halls, and seats | 8082 |
| `event-service` | Events, sessions, and tickets | 8083 |
| `order-service` | Holds, orders, Redis reservations, and WebSockets | 8084 |
| `payment-service` | Payment and refund processing through RabbitMQ events | 8085 |
| `waitingroom-service` | Waiting room queue and temporary admission tokens | 8086 |
| `common-contracts` | Shared DTOs, security components, exceptions, events, and configurations | — |

## Technologies

- Java 25
- Spring Boot 4.0.7
- Spring MVC / WebFlux / Spring Cloud Gateway
- Spring Security
- Spring Data JPA
- PostgreSQL 17
- Flyway
- Redis
- RabbitMQ 4
- WebSocket
- JWT/JJWT
- MapStruct and Lombok
- SpringDoc OpenAPI
- Actuator and Micrometer Prometheus
- Maven Wrapper
- Docker and Docker Compose

## Requirements

- Docker Engine with the Docker Compose plugin
- JDK 25 for running services without Docker

Check Docker:

```bash
docker --version
docker compose version
```

## Quick Start with Docker

Build the images and start the entire platform:

```bash
docker compose up --build
```

Run in the background:

```bash
docker compose up --build -d
```

Stop the containers:

```bash
docker compose down
```

Remove the containers and PostgreSQL, Redis, and RabbitMQ data:

```bash
docker compose down -v
```

After startup, the gateway is available at <http://localhost:8080>, and the RabbitMQ Management UI is available at <http://localhost:15672> (`guest` / `guest`).

## Seed Demo Data

The seed script creates an administrator, organization, city, venue, a 40-seat hall, event, manager, and cashier for API demonstrations.

Start the platform, then run:

```bash
./docker/seed/seed.sh
```

The script uses the gateway at `http://localhost:8080` and the `ticket-postgres` container. Override the base URL if needed:

```bash
BASE_URL=http://localhost:8080 ./docker/seed/seed.sh
```

Accounts created by the seed script:

| Username | Password | Role |
|---|---|---|
| `admin` | `Admin1234!` | Administrator |
| `manager` | `Manager1234!` | Organization manager |
| `cashier` | `Cashier1234!` | Venue cashier |
| `client` | `Client1234!` | Regular user |

## API Routes

External REST requests should be sent through the gateway on port `8080`.

| Group | Gateway prefix |
|---|---|
| Authentication and sessions | `/auth/**`, `/sessions/**` |
| Users | `/users/**` |
| Organizations | `/organizations/**` |
| Cities | `/cities/**` |
| Venues | `/venues/**` |
| Halls | `/halls/**` |
| Seats | `/seats/**` |
| Events | `/events/**` |
| Event sessions | `/event/sessions/**` |
| Tickets and reservations | `/tickets/**`, `/holds/**` |
| Orders | `/orders/**` |
| Waiting room | `/waiting-room/**` |
| WebSocket | `/ws/**` |

Gateway Swagger UI:

<http://localhost:8080/swagger-ui.html>

OpenAPI documents are available through the gateway:

- <http://localhost:8080/v3/api-docs/auth>
- <http://localhost:8080/v3/api-docs/infrastructure>
- <http://localhost:8080/v3/api-docs/event>
- <http://localhost:8080/v3/api-docs/order>
- <http://localhost:8080/v3/api-docs/waitingroom>

## Local Development

Start the infrastructure first:

```bash
docker compose up -d postgres redis rabbitmq
```

Build all modules:

```bash
./mvnw clean package
```

Run an individual service:

```bash
./mvnw -pl auth-service -am spring-boot:run
```

Any module can be started similarly by replacing `auth-service` with the required Maven artifact:

```bash
./mvnw -pl gateway-service -am spring-boot:run
./mvnw -pl infrastructure-service -am spring-boot:run
./mvnw -pl event-service -am spring-boot:run
./mvnw -pl order-service -am spring-boot:run
./mvnw -pl payment-service -am spring-boot:run
./mvnw -pl waitingroom-service -am spring-boot:run
```

When services run locally, Redis, PostgreSQL, and RabbitMQ are expected on `localhost` at ports `6379`, `5432`, and `5672`. Service settings can be overridden with environment variables from `application.properties`.

## Tests

Run tests for the entire project:

```bash
./mvnw test
```

Run tests for one module:

```bash
./mvnw -pl auth-service test
```

The Docker build uses the Maven `-DskipTests` flag to reduce build time. Run `./mvnw test` separately for a verification build.

## Monitoring

Start Prometheus using the Docker Compose monitoring profile:

```bash
docker compose --profile monitoring up --build -d
```

Prometheus: <http://localhost:9090>

Service metrics are available at:

```text
http://localhost:<port>/actuator/prometheus
```

The health endpoint for each service is:

```text
http://localhost:<port>/actuator/health
```

## Main Environment Variables

| Variable | Purpose | Default |
|---|---|---|
| `DB_HOST` | PostgreSQL host | `localhost` |
| `DB_PORT` | PostgreSQL port | `5432` |
| `DB_NAME` | Service database name | Service-dependent |
| `DB_USERNAME` | PostgreSQL username | `postgres` |
| `DB_PASSWORD` | PostgreSQL password | `postgres` |
| `REDIS_HOST` | Redis host | `localhost` |
| `REDIS_PORT` | Redis port | `6379` |
| `RABBITMQ_HOST` | RabbitMQ host | `localhost` |
| `RABBITMQ_PORT` | RabbitMQ port | `5672` |
| `MESSAGING_TRANSPORT` | Domain-event transport: `rabbit` or local implementation | `rabbit` |
| `INTERNAL_SECRET` | Trust secret shared by the gateway and internal services | Development value |
| `JWT_ACCESS_SECRET` | Access-token signing secret | Development value |
| `JWT_REFRESH_SECRET` | Refresh-token signing secret | Development value |
| `WAITING_ROOM_ENABLED` | Enables the waiting room | `false` |
| `WAITING_ROOM_TOKEN_SECRET` | Waiting room token secret | Development value |

Do not use the default secret values in production.
