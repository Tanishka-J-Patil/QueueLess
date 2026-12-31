# QueueLess

**Smart Clinic Appointment and Queue Management System**

QueueLess helps a single clinic with multiple doctors run one live queue per doctor per day—handling online bookings, walk-ins, check-ins, tokens (`Q001`), consultation progress, reordering, and estimated waiting times.

## Problem & Solution
- **Problem:** Patients wait without knowing their queue position or estimated waiting time, and clinics struggle to adapt when consultations overrun, patients cancel, or walk-ins arrive.
- **Solution:** A layered Spring Boot + React + MySQL 8 application enforcing DB-level uniqueness, `PESSIMISTIC_WRITE` concurrency locking, server-side RBAC, dynamic waiting-time estimates, and 10-second live polling.

## Roles & Features
- **Patient:** Self-register, browse doctors/slots, book/reschedule/cancel, self check-in (60 min before slot), track live token, position, and wait estimate.
- **Receptionist:** View today's counts, check in patients, add walk-ins (new or existing), call next, reorder waiting entries, mark no-show (15-min grace for `BOOKED`), cancel, search patients.
- **Doctor:** View today's queue and appointments, start first waiting patient, complete consultation (records duration), update own availability.
- **Admin:** Dashboard metrics (including average wait), daily reports, create/manage/activate doctors and receptionists, manage users, configure clinic timings and slot length.

## Stack
- **Backend:** Java 21, Spring Boot 4.2.1 (`webmvc`, `data-jpa`, `security`, `validation`, `flyway`), MySQL Connector/J, `jjwt` 0.13.0, springdoc OpenAPI 3.2.1, Maven Wrapper (`mvnw`).
- **Database:** MySQL 8 (Flyway migrations only, `ddl-auto=validate`).
- **Frontend:** React 19.3.1 (JS), Vite 8.4.6, React Router 7.18.8, Axios 1.23.0, plain CSS.
- **Testing & CI:** JUnit, Mockito, Spring Boot Test, REST Assured 7.0.1, GitHub Actions.

## Architecture & Docs
- [Architecture](docs/architecture.md)
- [Database Design (ER Diagram)](docs/database-design.md)
- [API Documentation](docs/api-documentation.md)
- [Test Plan (TDD)](docs/test-plan.md)
- [Test Cases](docs/test-cases.md)
- [Defect Report](docs/defect-report.md)

Swagger UI: `http://localhost:8080/swagger-ui.html` (supports JWT Bearer auth via **Authorize**).

## Setup & Environment Variables
1. Prerequisites: JDK 21 (`JAVA_HOME`), Node.js LTS, MySQL 8 running on `localhost:3306`, Git.
2. Copy `.env.example` to `.env` in the repo root and set `DB_PASSWORD`, `TEST_DB_PASSWORD`, `JWT_SECRET` (32+ bytes), `ADMIN_EMAIL`, and `ADMIN_PASSWORD`. Use a unique random secret; the application refuses startup when the configured JWT secret is shorter than 32 bytes.
3. Copy `frontend/.env.example` to `frontend/.env` (`VITE_API_BASE_URL=http://localhost:8080`).
4. Create databases in MySQL:
   ```sql
   CREATE DATABASE IF NOT EXISTS queueless CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
   CREATE DATABASE IF NOT EXISTS queueless_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
   ```

## Running Locally
- **Backend:** from `backend/`, run `.\mvnw.cmd spring-boot:run` (Windows) or `./mvnw spring-boot:run` (macOS/Linux).
- **Frontend:** from `frontend/`, run `npm install` then `npm run dev` (`http://localhost:5173`).
- **Tests:** from `backend/`, run `.\mvnw.cmd verify` (uses `queueless_test`).
- **Frontend tests:** from `frontend/`, run `npm test`.
- **Browser E2E:** from `frontend/`, run `npx playwright install chromium` once, then `npm run test:e2e` while the backend is running.

## Demo Accounts (`dev` profile only)
`DevDataSeeder` seeds demo data automatically on startup when `dev` profile is active:
- **Admin:** configured via `ADMIN_EMAIL` / `ADMIN_PASSWORD` in `.env`
- **Doctor 1:** `doctor1@queueless.local` / `Doctor@123`
- **Doctor 2:** `doctor2@queueless.local` / `Doctor@123`
- **Receptionist:** `reception@queueless.local` / `Reception@123`
- **Patient:** `patient@queueless.local` / `Patient@123`

## Known Limitations & Future Work
- JWT logout discards the token client-side (no server-side token revocation/blocklist).
- Polling every 10s instead of WebSockets (by design / scope).
- Future work: notifications (SMS/email), per-doctor slot durations, multi-clinic support, refresh tokens.
