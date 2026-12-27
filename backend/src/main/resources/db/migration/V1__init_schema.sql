-- Phase 1 schema for Prior Authorization Assistant (synthetic data only)
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    role VARCHAR(50) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE patients (
    id BIGSERIAL PRIMARY KEY,
    mrn VARCHAR(50) NOT NULL UNIQUE,
    full_name VARCHAR(150) NOT NULL,
    dob DATE NOT NULL,
    insurer_name VARCHAR(100) NOT NULL,
    member_id VARCHAR(80) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE cases (
    id BIGSERIAL PRIMARY KEY,
    case_number VARCHAR(50) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL REFERENCES patients(id),
    procedure_code VARCHAR(30) NOT NULL,
    procedure_name VARCHAR(150) NOT NULL,
    insurer_name VARCHAR(100) NOT NULL,
    prior_auth_required BOOLEAN NOT NULL,
    clinical_notes TEXT NOT NULL,
    draft_request TEXT,
    status VARCHAR(40) NOT NULL,
    decision_notes TEXT,
    created_by BIGINT REFERENCES users(id),
    decided_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    submitted_at TIMESTAMPTZ,
    decided_at TIMESTAMPTZ
);

CREATE INDEX idx_cases_status ON cases(status);
CREATE INDEX idx_cases_patient_id ON cases(patient_id);

CREATE TABLE criteria_results (
    id BIGSERIAL PRIMARY KEY,
    case_id BIGINT NOT NULL REFERENCES cases(id) ON DELETE CASCADE,
    criterion_code VARCHAR(50) NOT NULL,
    criterion_label VARCHAR(255) NOT NULL,
    met BOOLEAN NOT NULL,
    supporting_quote TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_criteria_results_case_id ON criteria_results(case_id);

CREATE TABLE audit_log (
    id BIGSERIAL PRIMARY KEY,
    case_id BIGINT NOT NULL REFERENCES cases(id) ON DELETE CASCADE,
    actor_username VARCHAR(100) NOT NULL,
    actor_role VARCHAR(50) NOT NULL,
    action VARCHAR(60) NOT NULL,
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_log_case_id ON audit_log(case_id);
