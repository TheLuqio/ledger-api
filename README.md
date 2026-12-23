# ledger-api

[![CI](https://github.com/TheLuqio/ledger-api/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/TheLuqio/ledger-api/actions/workflows/ci.yml)

A REST API for accounts and money transfers, built on double-entry bookkeeping.
It is designed so that money is never lost, created or moved twice, even when many
requests hit the same account at once.

- **Double entry:** every transfer writes one debit and one credit
- **Safe under load:** row locks prevent overdrafts and deadlocks, tested with 200 transfers at once
- **Safe to retry:** idempotency keys make sure a repeated request moves money once
- **Fraud checks:** suspicious transfers are held until someone approves or rejects them
- **Append-only ledger:** a database trigger refuses changes to past entries

**Stack:** Java 21, Spring Boot 4, PostgreSQL 17, Flyway, Testcontainers, Docker, GitHub Actions

## Run it

You only need Docker.

```bash
git clone https://github.com/TheLuqio/ledger-api.git
cd ledger-api
docker compose up --build
```

Then open http://localhost:8080/swagger-ui.html and:

1. open two accounts in `EUR`
2. deposit `5000` (50.00 EUR) into the first one, with any `Idempotency-Key`
3. transfer `1050` to the second one, with a new `Idempotency-Key`
4. send the same transfer again: you get the same transfer back and no money moves

## Architecture

```mermaid
flowchart LR
    Client -->|HTTP and JSON| Controllers
    subgraph app [Spring Boot application]
        Controllers --> TransferService
        Controllers --> AccountService
        Controllers --> LedgerService
        TransferService --> IdempotencyService
        TransferService --> FraudService
        TransferService --> AccountService
        TransferService --> LedgerService
    end
    AccountService --> DB[(PostgreSQL)]
    LedgerService --> DB
    TransferService --> DB
    IdempotencyService --> DB
    FraudService --> DB
```

A transfer is one database transaction. If any step fails, nothing is saved.

```mermaid
sequenceDiagram
    participant C as Client
    participant T as TransferService
    participant D as PostgreSQL
    C->>T: POST /transfers with Idempotency-Key
    T->>D: Claim the key
    alt Key already used for the same request
        T-->>C: The original transfer
    else New key
        T->>D: Lock both accounts, lower id first
        T->>T: Check status, currency and funds
        T->>T: Apply the fraud rules
        alt Suspicious
            T->>D: Save the transfer as HELD with the reasons
        else Normal
            T->>D: Save transfer, debit, credit and balances
        end
        T->>D: Commit
        T-->>C: 201 with the new transfer
    end
```

## Data model

```mermaid
erDiagram
    accounts ||--o{ transfers : "pays or receives"
    accounts ||--o{ ledger_entries : has
    transfers ||--o{ ledger_entries : "one debit, one credit"
    transfers ||--o{ fraud_flags : "held because of"
    transfers ||--o| idempotency_keys : "created by"
    accounts {
        uuid id PK
        varchar type
        varchar currency
        varchar status
        bigint balance_minor
    }
    transfers {
        uuid id PK
        uuid from_account_id FK
        uuid to_account_id FK
        bigint amount_minor
        varchar status
    }
    fraud_flags {
        uuid transfer_id PK
        varchar rule PK
        varchar detail
    }
    ledger_entries {
        bigint id PK
        uuid transfer_id FK
        uuid account_id FK
        varchar direction
        bigint amount_minor
    }
    idempotency_keys {
        varchar idempotency_key PK
        varchar request_hash
        uuid transfer_id FK
    }
```

## API

| Method | Path | Result |
| --- | --- | --- |
| POST | `/api/v1/accounts` | Opens an account in EUR, USD or GBP |
| GET | `/api/v1/accounts/{id}` | Returns the account and its balance |
| GET | `/api/v1/accounts/{id}/entries` | Lists ledger entries, newest first |
| POST | `/api/v1/accounts/{id}/deposits` | Adds money from the system funding account |
| POST | `/api/v1/transfers` | Moves money between two accounts |
| GET | `/api/v1/transfers/{id}` | Returns a transfer with its ledger entries |
| GET | `/api/v1/reviews` | Lists held transfers with the reasons |
| POST | `/api/v1/reviews/{transferId}/approve` | Moves the money of a held transfer |
| POST | `/api/v1/reviews/{transferId}/reject` | Refuses a held transfer |

Errors follow RFC 9457 (problem details). Every API response has an `X-Request-Id`
header, and the same id is in every log line of that request.

## Fraud rules

A transfer that breaks a rule is saved as `HELD` and no money moves until a reviewer
approves it. The limits can be changed in `application.yml`.

| Rule | A transfer is held if |
| --- | --- |
| `TOO_MANY_TRANSFERS` | the account already sent 5 in the last 60 seconds |
| `UNUSUAL_AMOUNT` | it is over 10 times the account's average, after at least 3 transfers |
| `NEW_RECIPIENT` | it is 1000.00 or more, to an account opened less than 24 hours ago |

Each rule is one class that implements `FraudRule`, so adding a rule does not change
existing code.

## Design decisions

**Money is a whole number of minor units.** A `double` cannot store 0.1 exactly, so
rounding errors add up. `1050` cents is always exact. Amounts such as `10.5` are
rejected, not rounded.

**Double entry instead of only a balance.** A balance alone cannot explain itself.
With two entries per transfer, every balance can be checked against its history, and
all balances together are always zero. Deposits come from a system funding account per
currency, the only accounts that may go negative.

**The balance is stored as well.** Reading it does not need to add up all entries. It
is updated in the same transaction as the entries, and the tests compare the two.

**Row locks instead of optimistic locking.** Busy accounts would cause many failed
attempts and retries with optimistic locking. With `SELECT ... FOR UPDATE`, transfers
wait briefly for their turn.

**Locks are taken in a fixed order.** If A to B and B to A each locked the paying
account first, both could wait for each other forever. Locking the lower id first
makes one of them simply wait.

**The idempotency key is saved with the transfer, in one transaction.** A second
request with the same key waits for the first one to finish. A refused request does not
use up its key, so it can be retried.

**Fraud rules run while the paying account is locked.** Transfers sent at the same
moment are checked one after the other, so they cannot slip past the limit together.

**The sender sees that a transfer is held, but not why.** Reasons are only listed under
`/reviews`, because they would tell a fraudster how to avoid the rules.

**A held transfer does not reserve money.** Funds and account status are checked again
on approval, so an approval can still be refused.

**The database enforces the most important rules too.** Constraints refuse negative
customer balances and a third entry for a transfer, and a trigger keeps the ledger
append-only, even if the application has a bug.

## Tests

You need Java 21, Maven and Docker. Testcontainers starts a temporary PostgreSQL.

```bash
mvn verify
```

The concurrency tests release up to 200 transfers at the same moment, 10 runs per
scenario:

- random transfers between 5 accounts: the total stays the same, nobody goes below zero
- transfers in both directions between 2 accounts: all complete, no deadlock
- 50 transfers from an account that can only pay for 10: exactly 10 complete

After each run, every balance must equal the sum of its ledger entries. Two more tests
check that 20 simultaneous transfers cannot pass the fraud limit, and that 8 simultaneous
approvals move the money once.

## Limits and next steps

- **No login.** Anyone who can reach the API can use it, including the fraud reviews, so
  it is for local use only. Reviews would need a separate staff role.
- **One funding account per currency.** Deposits in the same currency wait for each
  other. Splitting the funding account would remove that bottleneck.
- **Idempotency keys never expire.** A real service would delete old ones.
- **No currency conversion.** Both accounts must use the same currency.
