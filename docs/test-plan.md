# Test Plan

## Strategy
- **Unit (`com.queueless.unit`):** JUnit + Mockito with fixed `Clock` (`Asia/Kolkata`).
- **Integration / API (`com.queueless.integration`, `com.queueless.api`):** Spring Boot Test + REST Assured against real MySQL 8 `queueless_test` database, cleaned child→parent by `TestDatabaseCleaner`.
- **Concurrency (`com.queueless.concurrency`):** `ExecutorService` + `CountDownLatch` against real MySQL 8, 20 trials per scenario.

## TDD Evidence
1. **Status Transitions (`AppointmentStatusTransitionsTest`):**
   - Red run (stub returning `false`): `1 test, 1 failure — Unexpected transition result for BOOKED -> CHECKED_IN ==> expected: <true> but was: <false>`.
   - Green run (complete transition map): `1/1 passed` (all 49 from/to pairs validated).
2. **Waiting Time (`WaitingTimeServiceTest`):**
   - Red run (stubs returning `0.0` / `-1`): `4 tests, 3 failures — expected: <31> but was: <-1>, expected: <12.0> but was: <0.0>`.
   - Green run (last-20 average, `<5` fallback, serving overrun clamped to 2 min): `4/4 passed`.
3. **Double Booking (`AppointmentBookingTest` + `AppointmentConcurrencyTest`):**
   - Unit + 20-trial concurrent booking test verify exactly 1 winner and 409 conflicts for all losers.
