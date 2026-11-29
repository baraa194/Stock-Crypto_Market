# Testing & Concurrency Documentation

## 1. Overview

The Stock & Crypto Market Simulator uses automated testing to validate business logic, transaction integrity, and data consistency under concurrent financial operations.

The testing strategy focuses on preventing:

- Race conditions.
- Lost updates.
- Duplicate order execution.
- Wallet overspending.
- Asset overselling.
- Duplicate portfolio items.
- Partial transaction updates.
- Inconsistent order states.

## 2. Testing Stack

| Technology | Purpose |
|---|---|
| JUnit 5 | Automated and parameterized testing |
| Mockito | Unit testing and dependency mocking |
| Spring Boot Test | Application integration testing |
| Testcontainers | Real PostgreSQL testing environment |
| PostgreSQL | Database-level concurrency and transaction validation |
| ExecutorService | Concurrent task execution |
| CountDownLatch | Thread coordination |
| Maven Surefire | Unit test execution |
| Maven Failsafe | Integration test execution |
| GitHub Actions | Automated continuous integration |

## 3. Testing Strategy

### Unit Testing

Unit tests validate individual service methods and business rules using mocked dependencies.

The primary objective is to verify business logic independently of external infrastructure.

### Integration Testing

Integration tests execute real application services against a PostgreSQL database running inside a Docker container.

Unlike mocked tests, these tests validate actual database locking, transaction boundaries, persistence behavior, and concurrent modifications.

## 4. Concurrency Test Coverage

The integration test suite contains 10 test methods covering 12 test executions, including parameterized concurrency scenarios.

### 4.1 Order Execution Tests

**Class:** `OrderExecutionConcurrencyIT`

#### Test 1 — Duplicate Order Execution Prevention

**Method:** `shouldExecuteSameOrderOnlyOnce`

**Scenario:** Multiple tasks attempt to execute the same pending order.

**Concurrency levels:**

- 2 tasks.
- 10 tasks.
- 100 tasks.

**Expected behavior:**

- The order is executed exactly once.
- Only one corresponding trade is created.
- Duplicate financial operations are prevented.

**Protected against:** Race conditions and double execution.

#### Test 2 — Concurrent Order Reservations

**Method:** `shouldCreateOnlyOneOrderWhenBalanceIsInsufficientForBoth`

**Scenario:** Two concurrent buy orders attempt to reserve funds from the same wallet, while the available balance is sufficient for only one order.

**Expected behavior:**

- Only one order succeeds.
- The other order is rejected.
- Reserved funds remain consistent with the successful order.
- The wallet cannot reserve more than its available balance.

**Protected against:** Overspending and lost reservation updates.

#### Test 3 — Concurrent Order Execution and Cancellation

**Method:** `shouldEitherExecuteOrCancelOrderWhenBothAreRequestedConcurrently`

**Scenario:** One task attempts to execute an order while another attempts to cancel the same order.

**Expected behavior:**

- The final order status is either EXECUTED or CANCELLED.
- Both operations cannot succeed simultaneously.
- Reserved funds are released correctly.
- Wallet and trade records remain consistent with the final order status.

**Protected against:** Conflicting order state transitions and inconsistent financial records.

#### Test 4 — Transaction Rollback

**Method:** `shouldRollbackAllChangesWhenOrderExecutionFails`

**Scenario:** A database constraint deliberately causes ledger persistence to fail during order execution.

**Expected behavior:**

- The order execution transaction is rolled back.
- Wallet balances remain unchanged.
- No partial trade or portfolio updates are committed.
- The original order state is preserved.

**Protected against:** Partial transaction commits and financial data corruption.

### 4.2 Trade Concurrency Tests

**Class:** `TradeConcurrencyIT`

#### Test 5 — Concurrent Buy Trades

**Method:** `shouldExecuteConcurrentBuyTradesWithoutLostUpdate`

**Scenario:** Two buy trades modify the same wallet and existing portfolio item concurrently.

**Expected behavior:**

- Both valid trades succeed.
- Both wallet deductions are preserved.
- The final asset quantity reflects both purchases.

**Protected against:** Lost updates.

#### Test 6 — Concurrent Sell Trades

**Method:** `shouldPreventOversellingWhenTwoSellTradesExecuteConcurrently`

**Scenario:** Two sell trades attempt to sell a combined quantity greater than the available asset holdings.

**Expected behavior:**

- Only one sell operation succeeds.
- The other operation is rejected.
- Asset holdings never become negative.
- The wallet reflects only the successful trade.

**Protected against:** Overselling and inconsistent portfolio balances.

#### Test 7 — Concurrent Buy and Sell Trades

**Method:** `shouldMaintainDataConsistencyWhenBuyAndSellExecuteConcurrently`

**Scenario:** A buy trade and a sell trade execute concurrently against the same wallet and portfolio item.

**Expected behavior:**

- Both valid operations are processed.
- The final wallet balance reflects both operations.
- The final asset quantity is consistent with both trades.

**Protected against:** Conflicting updates and inconsistent financial state.

#### Test 8 — Concurrent First-Time Asset Purchases

**Method:** `shouldCreateOnlyOnePortfolioItemWhenFirstBuyTradesExecuteConcurrently`

**Scenario:** Two concurrent buy trades purchase an asset that does not yet exist in the user's portfolio.

**Expected behavior:**

- Both valid purchases succeed.
- Only one portfolio item is created for the asset.
- The final quantity reflects both purchases.

**Protected against:** Duplicate portfolio records and lost updates.

#### Test 9 — Buy Order vs. Market Buy

**Method:** `shouldPreventOverspendingWhenBuyOrderAndMarketBuyExecuteConcurrently`

**Scenario:** A buy order attempts to reserve funds while a market buy attempts to spend funds from the same wallet.

The available balance is insufficient for both operations.

**Expected behavior:**

- Only one operation succeeds.
- Reserved and available balances remain consistent.
- The wallet cannot spend funds already reserved by an order.

**Protected against:** Overspending across different transaction flows.

#### Test 10 — Sell Order vs. Market Sell

**Method:** `shouldPreventOversellingWhenSellOrderAndMarketSellExecuteConcurrently`

**Scenario:** A sell order attempts to reserve asset quantities while a market sell attempts to sell the same holdings.

The available quantity is insufficient for both operations.

**Expected behavior:**

- Only one operation succeeds.
- Reserved quantities remain consistent.
- The portfolio cannot sell assets already reserved by an order.

**Protected against:** Overselling across different transaction flows.

## 5. Concurrency Control Mechanisms

### Pessimistic Locking

Database-level pessimistic write locks are used to serialize conflicting operations on shared financial records.

Locking is applied to critical entities, including:

- Orders.
- Wallets.
- Portfolio items.

### Transaction Management

Spring-managed transactions ensure that related financial database operations either commit together or roll back together when execution fails.

### Persistence Context Consistency

Integration testing revealed that acquiring a database lock does not necessarily refresh an entity that has already been loaded into the JPA persistence context.

Explicit entity refreshing is used in critical locking paths to ensure that business decisions are based on current database state.

### Database Constraints

A composite uniqueness constraint on portfolio and asset identifiers provides an additional safeguard against duplicate portfolio items.

### Lock Ordering

A consistent lock acquisition order is used as a deadlock risk reduction strategy:

`Order → Wallet → PortfolioItem`

Operations acquire the applicable locks according to their requirements.

## 6. Concurrent Test Execution

Concurrent integration tests use:

- `ExecutorService` to manage worker threads.
- `CountDownLatch` to coordinate task execution.
- `Future` to retrieve results and propagate unexpected exceptions.
- Execution timeouts to detect stalled operations.
- Database assertions to validate the final persisted state.

Task coordination increases the opportunity for overlapping operations without relying on arbitrary sleep durations.

## 7. Test Environment and Isolation

Integration tests use a shared PostgreSQL Testcontainers instance.

The test infrastructure includes:

- `BaseIntegrationTest` for shared integration test configuration.
- `TestDataFactory` for reusable test data creation.
- A dedicated Spring test profile.
- Database cleanup before each test.
- An isolated database environment independent of the development database.

Database cleanup prevents records from previous test executions from affecting subsequent tests.

## 8. Running Tests Locally

### Prerequisites

- Compatible Java Development Kit.
- Maven.
- Docker running locally.

Navigate to the backend directory:

```bash
cd Backend
```

Run unit tests:

```bash
mvn clean test
```

Run unit and integration tests:

```bash
mvn clean verify
```

### Test Reports

Unit test reports:

`Backend/target/surefire-reports/`

Integration test reports:

`Backend/target/failsafe-reports/`

## 9. Continuous Integration

GitHub Actions automatically builds the backend and executes the test suite on pushes and pull requests targeting the main branch.

The CI workflow executes:

```bash
mvn -B clean verify
```

This provides automated regression detection for business logic, database transactions, and concurrency-sensitive operations.

Workflow configuration:

`.github/workflows/ci.yml`

## 10. Engineering Outcomes

The testing process helped identify and address several concurrency-related issues:

- Duplicate order execution.
- Lost wallet balance updates.
- Stale entities within the JPA persistence context.
- Conflicting order execution and cancellation.
- Concurrent overspending and overselling.
- Duplicate portfolio item creation risks.
- Partial transaction failures.

These tests provide regression coverage for critical financial operations.

## 11. Current Scope and Limitations

The current suite focuses on application-level concurrency, database consistency, and transaction integrity.

It does not establish production-level throughput, distributed-system reliability, or the absence of all possible deadlocks.

Future testing improvements may include:

- Dedicated deadlock and lock-timeout tests.
- API-level integration tests.
- Performance and load testing.
- Distributed concurrency testing.
- Additional transaction failure scenarios.