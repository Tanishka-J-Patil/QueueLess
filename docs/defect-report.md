# Defect Report

- **DEF-001 (Resolved, Medium):** `AuthApiIntegrationTest` / `AppointmentConcurrencyTest` cleanup deleted parent tables before child FK tables (`fk_appointments_patient`); fixed with shared `TestDatabaseCleaner` (child→parent, `*_test` guard), verified by consecutive passing `mvnw.cmd verify` runs.
