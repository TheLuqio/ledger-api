# ledger-api

A REST API for accounts and money transfers built on double-entry bookkeeping.
The goal is a small service that can never lose, create or duplicate money, even
when many requests hit the same account at once.

> Status: all core features work and are tested under concurrent load. API
> documentation is being polished.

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
that is the other side of every deposit. Errors follow RFC 9457 (problem
details).

## Deposits and transfers

| Method | Path | Result |
| --- | --- | --- |
| POST | `/api/v1/accounts/{id}/deposits` | Funds an account from the system account |
| POST | `/api/v1/transfers` | Moves money between two accounts |
| GET | `/api/v1/transfers/{id}` | Returns a transfer with its two ledger entries |
| GET | `/api/v1/accounts/{id}/entries` | Lists ledger entries, newest first |

Every transfer is one database transaction that:

1. locks both account rows, lower id first, so opposite transfers cannot deadlock
2. checks that both accounts are active, use the same currency and have the money
3. writes the transfer, one debit and one credit, and updates both balances

If any step fails, nothing is saved. Accounts are seen from the bank's side, so a
credit raises a customer's balance and a debit lowers it. Ledger entries are
append-only, enforced by a database trigger.

### Safe retries

Deposits and transfers need an `Idempotency-Key` header, for example a UUID. If a
client never got the answer, it sends the same request with the same key again.

| Request | Result |
| --- | --- |
| New key | Money moves, 201 |
| Same key, same request | The original transfer again, no money moves |
| Same key, different request | 422 |
| No key | 400 |

The key is saved in the same transaction as the transfer. A second request with
the same key waits for the first one to finish. A refused request does not use up
its key, so it can be retried, for example after adding money.

## Run the tests

Requirements: Java 21, Maven and a running Docker daemon (Testcontainers starts
a throwaway PostgreSQL for the tests).

```bash
mvn verify
```

The concurrency tests start up to 200 transfers at the same moment, 10 runs per
scenario:

- random transfers between 5 accounts: the total stays the same and nobody goes
  below zero
- transfers in both directions between 2 accounts: all complete, no deadlock
- 50 transfers from an account that can only pay for 10: exactly 10 complete

After each run, every balance must equal the sum of its ledger entries.

## Roadmap

- [x] Project skeleton, Docker Compose, Flyway, CI
- [x] Accounts
- [x] Transfers with double-entry ledger entries and row locking
- [x] Idempotency keys
- [x] Concurrency and invariant tests
- [ ] API documentation and design notes
