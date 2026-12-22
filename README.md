# ledger-api

A REST API for accounts and money transfers built on double-entry bookkeeping.
The goal is a small service that can never lose, create or duplicate money, even
when many requests hit the same account at once.

> Status: accounts work; transfers, idempotency and the
> concurrency test suite are being added step by step.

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

## Accounts

| Method | Path | Result |
| --- | --- | --- |
| POST | `/api/v1/accounts` | Opens an account, returns 201 |
| GET | `/api/v1/accounts/{id}` | Returns the account and its balance |

```json
{ "ownerName": "Ada Lovelace", "currency": "EUR" }
```

Balances are integers in minor units, so `1050` means 10.50 EUR. EUR, USD and
GBP are supported: each has a system funding account, created by a migration,
that will be the other side of every deposit. Errors follow RFC 9457 (problem
details).

## Run the tests

Requirements: Java 21, Maven and a running Docker daemon (Testcontainers starts
a throwaway PostgreSQL for the tests).

```bash
mvn verify
```

## Roadmap

- [x] Project skeleton, Docker Compose, Flyway, CI
- [x] Accounts
- [ ] Transfers with double-entry ledger entries and row locking
- [ ] Idempotency keys
- [ ] Concurrency and invariant tests
- [ ] API documentation and design notes
