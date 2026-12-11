# Fixed-Income RFQ Trading Platform

A SpringBoot monolith simulating a **fixed-income Request-for-Quote (RFQ) trading platform**.

Technologies used:
 - Java 11, Spring Boot, Spring Data JPA
 - H2 in-memory database
 - Maven

- [Fixed-Income RFQ Trading Platform](#fixed-income-rfq-trading-platform)
  - [Domain Entities](#domain-entities)
  - [REST Endpoints](#rest-endpoints)
  - [Authentication](#authentication)
  - [Seed Data](#seed-data)
  - [Running the Application](#running-the-application)
  - [Testing](#testing)

## Domain Entities

Three domain entities:
 - **Counterparty**
   - name
   - lei (Legal Entity Identifier)
   - creditLimit (BigDecimal)
   - availableCredit (BigDecimal)
 - **Bond**
   - isin (unique, e.g. US912828YK15)
   - issuer
   - couponRate (BigDecimal)
   - maturityDate (LocalDate)
   - availableNotional (BigDecimal — par amount available for trading)
 - **RFQ** (Request for Quote)
   - counterparty (manyToOne)
   - bond (manyToOne)
   - notionalAmount (BigDecimal — par amount requested)
   - side (BUY / SELL)
   - status (PENDING / QUOTED / EXECUTED / REJECTED)
   - executionPrice (BigDecimal — total settlement amount)
   - createdAt (Instant)

Counterparty and Bond must be in place before executing an RFQ. If the bond has insufficient available notional or the counterparty has insufficient available credit, an exception will be thrown. The core logic is in `RFQExecutionSaga.java`, which attempts to execute an RFQ in a single transaction.

A PATCH method endpoint exists for both `Counterparty` and `Bond` controllers to update credit / notional inventory.

A trade confirmation is sent to a counterparty whenever credit is added, handled by `TradeConfirmationService.java`.

## REST Endpoints

| Method | Path                   | Description                                      | Access |
|--------|------------------------|--------------------------------------------------|--------|
| GET    | `/counterparties`      | List all counterparties                          | Operator |
| POST   | `/counterparties`      | Create a counterparty                            | Operator |
| GET    | `/counterparties/{id}` | Get a counterparty by ID                         | Operator, or that counterparty |
| PUT    | `/counterparties/{id}` | Update a counterparty                            | Operator |
| PATCH  | `/counterparties/{id}` | Add or deduct credit (JSON: `amount`, `operation`) | Operator |
| DELETE | `/counterparties/{id}` | Delete a counterparty                            | Operator |
| GET    | `/bonds`               | List all bonds                                   | Any user |
| POST   | `/bonds`               | Create a bond                                    | Operator |
| GET    | `/bonds/{id}`          | Get a bond by ID                                 | Any user |
| PUT    | `/bonds/{id}`          | Update a bond                                    | Operator |
| PATCH  | `/bonds/{id}`          | Add or deduct notional (JSON: `amount`, `operation`) | Operator |
| DELETE | `/bonds/{id}`          | Delete a bond                                    | Operator |
| GET    | `/rfqs`                | List RFQs (counterparty users see only their own) | Any user |
| POST   | `/rfqs`                | Execute an RFQ for the caller's own counterparty | Counterparty |
| GET    | `/rfqs/{id}`           | Get an RFQ by ID                                 | Operator, or the RFQ's counterparty |
| DELETE | `/rfqs/{id}`           | Delete an RFQ                                    | Operator |

## Authentication

Every endpoint requires HTTP Basic authentication; unauthenticated requests get `401`, and requests outside the caller's role get `403`.

Users are configured through `rfq.security.users[n]` properties, normally set as environment variables. There are no built-in users, so with nothing configured every request is rejected.

| Property (env var for user 0)                              | Meaning |
|------------------------------------------------------------|---------|
| `username` (`RFQ_SECURITY_USERS_0_USERNAME`)               | Login name |
| `password` (`RFQ_SECURITY_USERS_0_PASSWORD`)               | Encoded password with its `{id}` prefix, e.g. `{bcrypt}$2a$10$...` |
| `role` (`RFQ_SECURITY_USERS_0_ROLE`)                       | `OPERATOR` or `COUNTERPARTY` |
| `counterparty-id` (`RFQ_SECURITY_USERS_0_COUNTERPARTY_ID`) | Counterparty the user trades for (required for `COUNTERPARTY`) |

`POST /rfqs` always executes for the authenticated user's counterparty. `counterpartyId` may be omitted from the body; if it is present and names a different counterparty the request is rejected with `403`.

## Seed Data

On startup the application loads:
- **Counterparty**: Acme Asset Management (LEI: 549300EXAMPLE12345678, credit limit: $50,000,000)
- **Bond**: US Treasury 2.75% 11/15/2030 (ISIN: US912828YK15, available notional: $100,000,000)
- **RFQ**: BUY $5,000,000 notional at $4,987,500 — status EXECUTED

## Running the Application

```bash
cd monolith
./mvnw spring-boot:run
```

The application starts on port `8080`. Configure at least one user (see [Authentication](#authentication)), then hit `/counterparties`, `/bonds`, and `/rfqs` with those credentials to verify the REST endpoints.

## Testing

```bash
cd monolith
./mvnw clean test
```

See `IntegrationTest.java` for the full set of use-cases covering RFQ execution, insufficient notional/credit, and missing counterparty/bond scenarios.
