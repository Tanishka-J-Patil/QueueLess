# Database Design

Schema is managed strictly by Flyway (`backend/src/main/resources/db/migration/V1__init_schema.sql`) with `spring.jpa.hibernate.ddl-auto=validate`.

```mermaid
erDiagram
    users ||--o| patients : "user_id (nullable)"
    users ||--o| doctors : "user_id"
    doctors ||--o{ doctor_availability : "doctor_id"
    patients ||--o{ appointments : "patient_id"
    doctors ||--o{ appointments : "doctor_id"
    clinic ||--o{ appointments : "clinic_id"
    appointments ||--o| queue_entries : "appointment_id"
    doctors ||--o{ queue_entries : "doctor_id"
    patients ||--o{ queue_entries : "patient_id"
    clinic ||--o{ queue_entries : "clinic_id"
    doctors ||--o{ token_counters : "doctor_id"
    appointments ||--o| consultation_records : "appointment_id"
    doctors ||--o{ consultation_records : "doctor_id"
    patients ||--o{ consultation_records : "patient_id"
```

## Database-Level Guarantees
- `users.email` unique.
- `patients.user_id` nullable & unique (walk-in patients without accounts).
- `appointments.active_marker` stored generated column (`1` for active statuses, `NULL` for `CANCELLED`/`NO_SHOW`):
  - `uk_appointments_doctor_slot (doctor_id, appointment_date, start_time, active_marker)`
  - `uk_appointments_patient_slot (patient_id, appointment_date, start_time, active_marker)`
- `queue_entries.serving_marker` stored generated column (`1` for `SERVING`, else `NULL`):
  - `uk_queue_entries_serving (doctor_id, serving_marker)`
- `uk_queue_entries_token (doctor_id, queue_date, token_number)`.
- `token_counters` primary key `(doctor_id, queue_date)` for gap-free, non-reused `Q001` tokens.
