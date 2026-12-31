# API Documentation

Interactive OpenAPI / Swagger UI (with JWT Bearer auth): `http://localhost:8080/swagger-ui.html`  
Raw OpenAPI JSON: `http://localhost:8080/v3/api-docs`

## Endpoints
- **Health (public):** `GET /api/health`
- **Auth:** `POST /api/auth/register` (public, PATIENT only), `POST /api/auth/login` (public), `GET /api/auth/me` (authenticated)
- **Doctors:** `GET /api/doctors?page=&size=` (public, paginated), `GET /api/doctors/{id}`, `GET /api/doctors/{id}/availability`, `GET /api/doctors/{id}/available-slots?date=` (public); `POST /api/doctors`, `PUT /api/doctors/{id}`, `PATCH /api/doctors/{id}/active` (ADMIN); `PUT /api/doctors/{id}/availability` (ADMIN or owning DOCTOR); `GET /api/doctors/{id}/appointments?date=` (ADMIN, RECEPTIONIST, owning DOCTOR)
- **Appointments:** `POST /api/appointments`, `PUT /api/appointments/{id}/cancel`, `PUT /api/appointments/{id}/reschedule` (PATIENT own / RECEPTIONIST any); `GET /api/appointments/my` (PATIENT, paginated); `GET /api/appointments/{id}` (authorized viewer); `GET /api/appointments?date=` (ADMIN/RECEPTIONIST, paginated); `POST /api/appointments/{id}/no-show` (RECEPTIONIST)
- **Patients:** `GET /api/patients?search=` (RECEPTIONIST/ADMIN, paginated)
- **Queue:** `POST /api/queue/check-in/{appointmentId}` (PATIENT own / RECEPTIONIST any); `POST /api/queue/walk-in`, `POST /api/queue/doctor/{doctorId}/call-next`, `POST /api/queue/{id}/no-show`, `PUT /api/queue/doctor/{doctorId}/order` (RECEPTIONIST); `GET /api/queue/doctor/{doctorId}?date=` (ADMIN, RECEPTIONIST, owning DOCTOR); `GET /api/queue/my-status` (PATIENT); `POST /api/queue/{id}/start`, `POST /api/queue/{id}/complete` (owning DOCTOR); `GET /api/queue/{id}/waiting-time` (authorized viewer)
- **Admin (ADMIN only):** `GET /api/admin/dashboard`, `GET /api/admin/doctors`, `GET /api/admin/reports/daily?date=`, `POST /api/admin/receptionists`, `GET /api/admin/users` (paginated), `PATCH /api/admin/users/{id}/active`, `GET|PUT /api/admin/clinic`

## Error Format
`{ "timestamp", "status", "code", "message", "fieldErrors": [{ "field", "message" }], "path" }`
