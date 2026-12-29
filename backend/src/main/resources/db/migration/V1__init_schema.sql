CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE patients (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NULL,
    full_name VARCHAR(120) NOT NULL,
    contact_number VARCHAR(30) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_patients_user_id UNIQUE (user_id),
    CONSTRAINT fk_patients_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE doctors (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    specialization VARCHAR(120) NOT NULL,
    contact_number VARCHAR(30) NULL,
    default_consultation_minutes INT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_doctors_user_id UNIQUE (user_id),
    CONSTRAINT fk_doctors_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE clinic (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    address VARCHAR(255) NOT NULL,
    contact_number VARCHAR(30) NULL,
    opening_time TIME NOT NULL,
    closing_time TIME NOT NULL,
    slot_minutes INT NOT NULL,
    created_at DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE doctor_availability (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    doctor_id BIGINT NOT NULL,
    day_of_week VARCHAR(10) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    available BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_doctor_availability_day UNIQUE (doctor_id, day_of_week),
    CONSTRAINT fk_doctor_availability_doctor FOREIGN KEY (doctor_id) REFERENCES doctors (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE appointments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    clinic_id BIGINT NOT NULL,
    appointment_date DATE NOT NULL,
    start_time TIME NULL,
    end_time TIME NULL,
    status VARCHAR(20) NOT NULL,
    booking_type VARCHAR(20) NOT NULL,
    active_marker TINYINT GENERATED ALWAYS AS (
        CASE
            WHEN status IN ('BOOKED', 'CHECKED_IN', 'WAITING', 'SERVING') THEN 1
            ELSE NULL
        END
    ) STORED,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_appointments_patient FOREIGN KEY (patient_id) REFERENCES patients (id),
    CONSTRAINT fk_appointments_doctor FOREIGN KEY (doctor_id) REFERENCES doctors (id),
    CONSTRAINT fk_appointments_clinic FOREIGN KEY (clinic_id) REFERENCES clinic (id),
    CONSTRAINT uk_appointments_doctor_slot UNIQUE (doctor_id, appointment_date, start_time, active_marker),
    CONSTRAINT uk_appointments_patient_slot UNIQUE (patient_id, appointment_date, start_time, active_marker),
    INDEX idx_appointments_doctor_date_status (doctor_id, appointment_date, status),
    INDEX idx_appointments_patient_date (patient_id, appointment_date),
    INDEX idx_appointments_date (appointment_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE queue_entries (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    appointment_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    patient_id BIGINT NOT NULL,
    clinic_id BIGINT NOT NULL,
    queue_date DATE NOT NULL,
    token_number VARCHAR(10) NOT NULL,
    queue_sequence INT NOT NULL,
    status VARCHAR(20) NOT NULL,
    check_in_time DATETIME(6) NOT NULL,
    serving_start_time DATETIME(6) NULL,
    completed_time DATETIME(6) NULL,
    serving_marker TINYINT GENERATED ALWAYS AS (
        CASE
            WHEN status = 'SERVING' THEN 1
            ELSE NULL
        END
    ) STORED,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_queue_entries_appointment UNIQUE (appointment_id),
    CONSTRAINT uk_queue_entries_token UNIQUE (doctor_id, queue_date, token_number),
    CONSTRAINT uk_queue_entries_serving UNIQUE (doctor_id, serving_marker),
    CONSTRAINT fk_queue_entries_appointment FOREIGN KEY (appointment_id) REFERENCES appointments (id),
    CONSTRAINT fk_queue_entries_doctor FOREIGN KEY (doctor_id) REFERENCES doctors (id),
    CONSTRAINT fk_queue_entries_patient FOREIGN KEY (patient_id) REFERENCES patients (id),
    CONSTRAINT fk_queue_entries_clinic FOREIGN KEY (clinic_id) REFERENCES clinic (id),
    INDEX idx_queue_entries_doctor_date_status_seq (doctor_id, queue_date, status, queue_sequence),
    INDEX idx_queue_entries_patient_date (patient_id, queue_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE token_counters (
    doctor_id BIGINT NOT NULL,
    queue_date DATE NOT NULL,
    last_number INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (doctor_id, queue_date),
    CONSTRAINT fk_token_counters_doctor FOREIGN KEY (doctor_id) REFERENCES doctors (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE consultation_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    appointment_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    patient_id BIGINT NOT NULL,
    start_time DATETIME(6) NOT NULL,
    end_time DATETIME(6) NOT NULL,
    duration_minutes INT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_consultation_records_appointment UNIQUE (appointment_id),
    CONSTRAINT fk_consultation_records_appointment FOREIGN KEY (appointment_id) REFERENCES appointments (id),
    CONSTRAINT fk_consultation_records_doctor FOREIGN KEY (doctor_id) REFERENCES doctors (id),
    CONSTRAINT fk_consultation_records_patient FOREIGN KEY (patient_id) REFERENCES patients (id),
    INDEX idx_consultation_records_doctor_end (doctor_id, end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
