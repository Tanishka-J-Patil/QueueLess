# Architecture

QueueLess is a layered monolith:

`React (Vite) -> REST (JSON) -> Spring Security (JWT) -> Controller -> Service (@Transactional) -> Repository (JPA) -> MySQL 8`

## Backend Packages (`backend/src/main/java/com/queueless/`)
- `config/`: `TimeConfig` (`Clock` in `Asia/Kolkata`), `OpenApiConfig` (Swagger JWT Bearer), `AdminSeeder`, `DevDataSeeder` (`dev` profile only).
- `controller/`: `HealthController`, `AuthController`, `ClinicController`, `DoctorController`, `AppointmentController`, `QueueController`, `PatientController`, `AdminController`.
- `service/`: `AuthService`, `ClinicService`, `DoctorService`, `AppointmentService`, `AppointmentStatusTransitions`, `QueueService`, `WaitingTimeService`, `AdminService`.
- `security/`: `SecurityConfig`, `JwtService`, `JwtAuthenticationFilter`, `AuthenticatedUser`, `RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`.
- `entity/`, `enums/`, `repository/`, `dto/`, `exception/` (`GlobalExceptionHandler` returning `{timestamp, status, code, message, fieldErrors[], path}`).

## Concurrency & Time Rules
- All mutations lock the `Doctor` row with `PESSIMISTIC_WRITE` under `READ_COMMITTED` isolation; overlap checks lock `Doctor` then `Patient`.
- All time logic uses the injected `Clock` bean (`Asia/Kolkata`).
- Frontend polls live queue views every 10 seconds only while visible and clears timers on unmount.
