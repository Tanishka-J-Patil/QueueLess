# QueueLess Progress

- **Done:** All phases (1–8) complete — Spring Boot 4.2.1 backend, Flyway `V1` schema + MySQL constraints, JWT RBAC (4 roles), booking/queue/waiting-time/admin APIs, all React pages, full unit/integration/API/concurrency tests, `OpenApiConfig`, `DevDataSeeder` (`dev` only), GitHub Actions CI, `README.md`, and `docs/*`.
- **Verified:** Backend `mvnw.cmd verify` passed (45/45, 0 failures, 0 errors); frontend `vite build` passed (575ms); `frontend/package-lock.json` present.
- **Not done / manual:** GitHub CI run (not pushed), manual browser E2E walkthrough, screenshots in README, clarifications b) and c) never provided.
- **Known issues:** JWT logout is client-side only; `DEF-001` resolved (see `docs/defect-report.md`).
