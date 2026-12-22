CREATE TABLE departments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    CONSTRAINT pk_departments PRIMARY KEY (id),
    CONSTRAINT uk_departments_name UNIQUE (name)
);

ALTER TABLE users ADD COLUMN department_id BIGINT NULL;
ALTER TABLE users ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN is_available BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users
    ADD CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments (id);

CREATE TABLE appointments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    scheduled_at DATETIME(6) NOT NULL,
    token VARCHAR(32) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    started_at DATETIME(6),
    completed_at DATETIME(6),
    CONSTRAINT pk_appointments PRIMARY KEY (id),
    CONSTRAINT uk_appointments_token UNIQUE (token),
    CONSTRAINT fk_appointments_patient FOREIGN KEY (patient_id) REFERENCES users (id),
    CONSTRAINT fk_appointments_doctor FOREIGN KEY (doctor_id) REFERENCES users (id),
    CONSTRAINT ck_appointments_status CHECK (status IN ('BOOKED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'))
);

CREATE INDEX idx_appointments_patient_schedule ON appointments (patient_id, scheduled_at);
CREATE INDEX idx_appointments_doctor_schedule ON appointments (doctor_id, scheduled_at);
CREATE INDEX idx_appointments_status_schedule ON appointments (status, scheduled_at);
