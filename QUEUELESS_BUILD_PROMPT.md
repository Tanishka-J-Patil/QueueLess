# QueueLess: Build Prompt for Antigravity

**QueueLess – Smart Clinic Appointment and Queue Management System**

## 0. How you must work

Act as a senior Java full-stack engineer, database designer and QA engineer. The open folder `QueueLess` is the repository root. Build inside it; do not create a nested `QueueLess/QueueLess`.

This file is the source of truth. If something is ambiguous or contradicts itself, ask me before coding.

Rules:
1. Do ONE phase at a time (section 12). Stop at the end of each phase and wait for me to type `APPROVED`.
2. At the start of each phase, list the files you will create or change and the decisions involved. Wait for my OK.
3. Read existing files before editing them. Do not overwrite working code without reason.
4. Never say a test or build passed unless you ran it. Paste the command and its summary output.
5. No TODOs, stubs or fake data in a module you call complete.
6. Do not add a dependency or technology without explaining why and getting my OK.
7. Fix compile and test failures before moving on. Never delete or weaken a test to make it pass.
8. Keep `PROGRESS.md` updated: phase status, decisions, commands, known issues. Read it first in every new session.
9. Make small commits (`feat:`, `fix:`, `test:`, `docs:`). Never commit secrets, `target/`, `node_modules/`, `dist/` or `.env`.
10. After each phase, explain the important code to me simply, with 3–5 viva questions and answers.

### First action (before Phase 1)
Inspect the folder, then check `java -version`, `mvn -version`, `node -v`, `npm -v`, `mysql --version`, `git --version`. Report what is missing and how to install it on my OS. Do not install anything without asking.

## 1. Problem and scope

Patients wait at clinics without knowing their queue position or likely waiting time. Appointment systems often handle bookings but not live changes: long consultations, cancellations, no-shows and walk-ins.

QueueLess serves **one clinic, multiple doctors, one queue per doctor per day**, with fictional demo data.

**Out of scope:** multiple hospitals, mobile app, payments, video calls, AI, GPS, SMS, email, medical records, microservices, WebSockets, complex priority scoring, advanced analytics.

## 2. Stack

- **Backend:** Java 21, Spring Boot, Spring Web, Spring Data JPA, Hibernate, Spring Security, Bean Validation, Maven (with wrapper `mvnw`)
- **Database:** MySQL 8, schema managed only by Flyway (`ddl-auto=validate`)
- **Frontend:** React (JavaScript), Vite, React Router, Axios, plain CSS
- **Testing:** JUnit 5, Mockito, Spring Boot Test, REST Assured
- **Tools:** Git, GitHub Actions, springdoc OpenAPI

Check the official sites for current stable, supported, mutually compatible versions before choosing. Confirm springdoc, Flyway's MySQL support and REST Assured work with the chosen Spring Boot version. Report the versions and pin them. No Node/Express backend, no MongoDB, no H2 (tests use real MySQL).

## 3. Architecture

Layered monolith: `React → REST (JSON) → Controller → Service → Repository → MySQL`

```
QueueLess/
  backend/src/main/java/com/queueless/
    config/ controller/ dto/ entity/ enums/ exception/
    repository/ security/ service/ validation/
  backend/src/main/resources/db/migration/
  backend/src/test/java/com/queueless/{unit,integration,api,concurrency}/
  frontend/src/{components,pages,services,context,hooks,styles}/
  docs/
  .github/workflows/ci.yml
  README.md  PROGRESS.md  .env.example  .gitignore
```

- Controllers only validate and delegate. Business rules and `@Transactional` live in services.
- Return DTOs, never entities. Use constructor injection. Keep relationships unidirectional and lazy unless needed.
- Inject a `Clock` bean (zone `Asia/Kolkata`). Never call `LocalDateTime.now()` without it, so time rules are testable.
- One error format from `@RestControllerAdvice`: `{timestamp, status, code, message, fieldErrors[], path}`.
- Status codes: 400 validation, 401 unauthenticated, 403 forbidden, 404 missing, 409 conflict or invalid transition.

## 4. Roles and permissions

| Action | Patient | Receptionist | Doctor | Admin |
|---|---|---|---|---|
| Register self | yes | no | no | no |
| Book / cancel / reschedule | own | any | no | view only |
| Check in | own | any | no | no |
| Walk-in, call next, no-show, reorder | no | yes | no | no |
| Start / complete consultation | no | no | own queue | no |
| View queue | own status | all | own | view |
| Manage doctors, staff, clinic settings, reports | no | no | no | yes |

Doctors may update only their own availability. Enforce every rule on the backend, including ownership (a patient changing an ID in a URL must get 403 or 404). The frontend hiding a button is not security.

Public registration creates PATIENT only. Admin creates doctors and receptionists. The first admin is seeded from `ADMIN_EMAIL` and `ADMIN_PASSWORD` environment variables.

Auth: BCrypt, stateless JWT with expiry, secret from `JWT_SECRET`. Logout discards the token on the client; document this limitation. Reject deactivated users on every request. Configure CORS for the frontend origin only.

## 5. Data model

All tables have an `id` primary key, foreign keys and `created_at`.

| Table | Columns |
|---|---|
| users | name, email (unique), password_hash, role, active |
| patients | user_id (**nullable**, unique), full_name, contact_number |
| doctors | user_id (unique), specialization, contact_number, default_consultation_minutes, active |
| clinic | name, address, contact_number, opening_time, closing_time, slot_minutes |
| doctor_availability | doctor_id, day_of_week, start_time, end_time, available |
| appointments | patient_id, doctor_id, clinic_id, appointment_date, start_time (nullable for walk-ins), end_time, status, booking_type (ONLINE, WALK_IN), updated_at |
| queue_entries | appointment_id (unique), doctor_id, patient_id, clinic_id, queue_date, token_number, queue_sequence, status, check_in_time, serving_start_time, completed_time |
| token_counters | doctor_id, queue_date, last_number; primary key (doctor_id, queue_date) |
| consultation_records | appointment_id (unique), doctor_id, patient_id, start_time, end_time, duration_minutes |

Walk-in patients may have no account, which is why `patients.user_id` is nullable and the patient has its own name.

A doctor's `default_consultation_minutes` is used for waiting estimates. The clinic's `slot_minutes` is used for booking slots unless I ask for per-doctor slots.

### Database-level guarantees
- Unique token: `(doctor_id, queue_date, token_number)`.
- No double booking. MySQL has no partial unique index, so add a generated column `active_marker` that is `1` for active statuses and `NULL` for CANCELLED and NO_SHOW. Add unique `(doctor_id, appointment_date, start_time, active_marker)` and `(patient_id, appointment_date, start_time, active_marker)`.
- One SERVING patient per doctor: generated column `serving_marker` that is `1` when status is SERVING, else `NULL`. Add unique `(doctor_id, serving_marker)`.
- Index the columns used by daily queue and appointment queries.

## 6. Business rules

### 6.1 Status transitions
| From | Allowed next |
|---|---|
| BOOKED | CHECKED_IN, CANCELLED, NO_SHOW |
| CHECKED_IN | WAITING, CANCELLED, NO_SHOW |
| WAITING | SERVING, CANCELLED, NO_SHOW |
| SERVING | COMPLETED |
| COMPLETED, CANCELLED, NO_SHOW | none |

Put this table in ONE class and unit-test every from/to pair. Invalid transitions return 409.

Check-in moves BOOKED → CHECKED_IN → WAITING in one transaction and creates the queue entry. BOOKED → NO_SHOW is allowed only 15 minutes or more after the slot start. Appointment and queue entry statuses must be updated together by one service.

### 6.2 Booking
Reject if: doctor inactive; past date or time; more than 30 days ahead; doctor not available that weekday; outside doctor availability or clinic hours; time not on a slot boundary; slot taken; patient has an overlapping active appointment. Rescheduling applies the same checks and is allowed only while BOOKED. Cancellation is allowed any time before SERVING.

### 6.3 Check-in and walk-ins
Check-in is for today only; patients may self check-in from 60 minutes before their slot. A second check-in returns 409. A walk-in creates a patient (if needed), an appointment and a queue entry in one transaction, only if the doctor is active and available today.

### 6.4 Tokens
Format `Q001`, per doctor per day. Get the number from `token_counters` inside the check-in transaction. Never use `count(*)` or `max()+1` on queue entries. Numbers are never reused.

### 6.5 Queue order
`queue_sequence` decides the order; the token is only an identity.
- A checking-in online patient is placed among waiting online patients by slot time, ahead of waiting walk-ins.
- A walk-in is appended at the end.
- A receptionist may reorder WAITING entries only; preserve that order on later insertions.
- The SERVING patient is never moved.

### 6.6 Call next and consultations
- `call-next` (receptionist) picks the first WAITING entry and makes it SERVING. It fails with 409 if someone is already SERVING or nobody is waiting.
- `start` (doctor) does the same for the doctor's own queue, and only for the first eligible entry.
- `complete` sets the end time, writes the consultation record with duration, and marks COMPLETED. It does not auto-start the next patient.

### 6.7 Concurrency
Every booking, check-in, reorder, call-next, start, complete, cancel and no-show must first take a `PESSIMISTIC_WRITE` lock on the doctor row, then re-read state and validate. Use `READ_COMMITTED` isolation so the re-read is fresh. Keep transactions short. Translate unique-constraint and lock failures into 409. Never rely on `synchronized`. Keep lock order consistent; for patient overlap checks, lock the doctor first, then the patient.

## 7. Waiting-time estimate

Put this in its own `WaitingTimeService`, as pure logic that is easy to test.

```
avg = mean of the doctor's last 20 completed consultation durations
      (use default_consultation_minutes if fewer than 5 records)
remaining = if someone is SERVING: max(avg - elapsed, 2), else 0
estimate = remaining + (waiting patients ahead × avg)
```

Example: avg 12, current patient 5 minutes in, 2 waiting ahead → 7 + 24 = **31 minutes**.

If the doctor is unavailable or inactive, return no number and a clear message. The patient being served has estimate 0. Always show "about N min", never an exact promise. Cancelled and no-show entries are never counted.

## 8. API

```
POST /api/auth/register | /api/auth/login        GET /api/auth/me

GET  /api/doctors            GET /api/doctors/{id}
POST /api/doctors            PUT /api/doctors/{id}
PATCH /api/doctors/{id}/active
GET|PUT /api/doctors/{id}/availability
GET  /api/doctors/{id}/available-slots?date=
GET  /api/doctors/{id}/appointments?date=

POST /api/appointments       GET /api/appointments/my
GET  /api/appointments/{id}  GET /api/appointments?date=
PUT  /api/appointments/{id}/cancel
PUT  /api/appointments/{id}/reschedule

GET  /api/patients?search=
POST /api/queue/check-in/{appointmentId}
POST /api/queue/walk-in
GET  /api/queue/doctor/{doctorId}
GET  /api/queue/my-status
POST /api/queue/doctor/{doctorId}/call-next
POST /api/queue/{id}/start | complete | no-show
POST /api/appointments/{id}/no-show
PUT  /api/queue/doctor/{doctorId}/order
GET  /api/queue/{id}/waiting-time

GET  /api/admin/dashboard    GET /api/admin/doctors
GET  /api/admin/reports/daily?date=
POST /api/admin/receptionists
GET  /api/admin/users        PATCH /api/admin/users/{id}/active
GET|PUT /api/admin/clinic
```

Paginate list endpoints that can grow. Public and patient responses must never expose other patients' names or contact details. Document all endpoints in Swagger with auth support.

## 9. Frontend

Pages: Login, Register, Patient dashboard, Doctor list, Doctor details, Book appointment, My appointments, Queue tracking, Receptionist dashboard, Doctor dashboard, Admin dashboard, Doctor management, Reports.

- **Patient:** welcome, doctors, upcoming appointments and history; tracking shows token, doctor, date, position, patients ahead, estimate and status.
- **Receptionist:** today's counts by status, doctor selector, queue table, check-in, call next, no-show, cancel, reorder, patient search, walk-in form.
- **Doctor:** name, today's appointments, current patient, next patients, completed list, Start and Complete.
- **Admin:** counts of doctors, receptionists, patients and appointment statuses, average waiting time (check-in to serving start), doctor and receptionist management, clinic timings and slot length.

Rules: protected routes by role; one Axios instance with token and 401 handling; loading, empty and error states with retry; confirm before cancel, no-show and complete; disable buttons while a request is in flight; responsive; no unnecessary animation.

Poll queue views every 10 seconds only while open and visible, clear the timer on unmount, and show "last updated". Never change queue state locally without server confirmation.

## 10. Testing

Integration, API and concurrency tests use a separate `queueless_test` MySQL database.

- **Auth:** valid registration, duplicate email, wrong password, password is hashed, 401, 403 per role, deactivated user, cannot self-register as admin.
- **Appointments:** success, past date, unavailable or inactive doctor, taken slot, overlap, cancel, rebook a cancelled slot, reschedule, other patient's access.
- **Queue:** token sequence, order including walk-ins and reorder, check-in, duplicate check-in, call next, start, complete, cancel, no-show, doctor cannot touch another queue, independent queues, all transitions.
- **Waiting time:** 0, 1 and many ahead; no history; fewer than 5 records; someone serving; serving overrun; doctor unavailable. Use a fixed `Clock`.
- **End to end:** register → login → book → check in → token → start → complete → queue updates → patient sees it.
- **Concurrency (real DB, `ExecutorService` + `CountDownLatch`, repeat each 20 times):** many patients book one slot (exactly 1 succeeds); two call-next requests (exactly 1 succeeds); 20 simultaneous check-ins (20 unique tokens, no gaps, no errors).

**TDD:** do at least double booking, status transitions and waiting time test-first. Show the failing run, then the passing run, and record both in `docs/test-plan.md`.

**QA documents:** test plan, scenarios, test case table (ID, preconditions, steps, expected, actual, status), defect template and log (ID, title, description, steps, expected, actual, severity, status), execution summary. Log only defects really found.

## 11. CI and documentation

GitHub Actions on push and pull request: checkout, Java 21 with Maven cache, MySQL 8 service with health check, `./mvnw verify`, Node LTS, `npm ci`, `npm run build`. Use throwaway CI-only credentials.

README: title, problem, solution, features, roles, stack, architecture, database, Swagger link, installation, environment variables, running backend and frontend, running tests, demo accounts (dev profile only), screenshots, limitations, future work.

`docs/`: `architecture.md`, `database-design.md` (with a Mermaid ER diagram), `api-documentation.md`, `test-plan.md`, `test-cases.md`, `defect-report.md`. Docs must match the code.

## 12. Phases and exit checks

| Phase | Build | Done when |
|---|---|---|
| 1 Setup | Structure, Spring Boot, React, MySQL config, `.env.example`, health check, README | Backend and frontend both start; DB connects |
| 2 Data and auth | Flyway migrations, entities, repositories, JWT, roles, admin seed, auth tests | All four roles log in; 401/403 tests pass |
| 3 Doctors and appointments | Doctor management, availability, slots, book, cancel, reschedule | Booking tests and slot concurrency test pass |
| 4 Queue | Tokens, check-in, walk-in, order, call next, start, complete, no-show | Queue and concurrency tests pass |
| 5 Waiting time | Durations, average, estimate service and endpoint | Waiting-time tests pass |
| 6 Frontend | All pages wired to real APIs | Each role's full workflow works in the browser |
| 7 QA | Remaining tests, QA documents, defect fixes | Full suite passes; documents filled from real runs |
| 8 Finish | Swagger, CI, README, diagrams, demo data, regression | CI green on GitHub; fresh clone runs from README |

At the end of each phase report: what was built, commands run with results, how I can check it manually, known limitations, and the suggested commit. Then stop.

After Phase 8, give an honest completion report: implemented, tested, not done, known limitations and real test results.

## START NOW
Do the first action in section 0. Then, before writing any code, explain the architecture, folder structure, dependencies with versions, database approach and development sequence. Ask your questions and wait for my OK to begin Phase 1.
