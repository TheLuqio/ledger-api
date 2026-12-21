# ledger-api

A REST API for accounts and money transfers built on double-entry bookkeeping.
The goal is a small service that can never lose, create or duplicate money, even
when many requests hit the same account at once.

> Status: project skeleton. Accounts, transfers, idempotency and the concurrency
> test suite are being added step by step.

## Tech stack

- Java 21, Spring Boot 4 (Web MVC, Data JPA, Validation, Actuator)
- PostgreSQL 17 with Flyway migrations
- springdoc-openapi (Swagger UI)
- JUnit 5, AssertJ, Testcontainers
- Docker Compose, GitHub Actions

## Run it

Requirements: Docker.

```bash
docker compose up --build
```

- Health check: http://localhost:8080/actuator/health
- API docs: http://localhost:8080/swagger-ui.html

To run the app from your IDE instead, start only the database with
`docker compose up db` and run `LedgerApiApplication`.

## Run the tests

Requirements: Java 21, Maven and a running Docker daemon (Testcontainers starts
a throwaway PostgreSQL for the tests).

```bash
mvn verify
```

## Roadmap

- [x] Project skeleton, Docker Compose, Flyway, CI
- [ ] Accounts
- [ ] Transfers with double-entry ledger entries and row locking
- [ ] Idempotency keys
- [ ] Concurrency and invariant tests
- [ ] API documentation and design notes
