# QueueLess Progress

- **Done:** All phases (1–8) complete — Spring Boot 4.2.1 backend, Flyway `V1` schema + MySQL constraints, JWT RBAC (4 roles), booking/queue/waiting-time/admin APIs, all React pages, full unit/integration/API/concurrency tests, `OpenApiConfig`, `DevDataSeeder` (`dev` only), GitHub Actions CI, `README.md`, and `docs/*`.
- **Verified:** Backend `mvnw.cmd verify` passed (46/46, 0 failures, 0 errors) with a valid 32-byte JWT secret; frontend `npm ci`, `npm test`, `npm run test:e2e`, and `vite build` passed; public doctor listing is paginated; `frontend/package-lock.json` is present.
- **Not done / manual:** GitHub Actions must be observed from a pushed branch/PR, and manual browser E2E plus screenshots remain to be performed.
- **Known issues:** JWT logout is client-side only; `DEF-001` resolved (see `docs/defect-report.md`).
