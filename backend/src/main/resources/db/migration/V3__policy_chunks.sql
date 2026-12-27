-- Phase 2: criteria status (met/not_met/unclear), policy passage, and pgvector policy_chunks

ALTER TABLE criteria_results
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'not_met',
    ADD COLUMN IF NOT EXISTS policy_passage TEXT;

UPDATE criteria_results
SET status = CASE WHEN met THEN 'met' ELSE 'not_met' END;

CREATE TABLE IF NOT EXISTS policy_chunks (
    id BIGSERIAL PRIMARY KEY,
    policy_id VARCHAR(60) NOT NULL,
    chunk_key VARCHAR(80) NOT NULL UNIQUE,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    embedding vector(384) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
