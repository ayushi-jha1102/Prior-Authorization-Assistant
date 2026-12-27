-- Phase 3: Async Kafka analysis status and idempotency tracking

ALTER TABLE cases
    ADD COLUMN IF NOT EXISTS analysis_request_id VARCHAR(64),
    ADD COLUMN IF NOT EXISTS analysis_status VARCHAR(30) NOT NULL DEFAULT 'NONE',
    ADD COLUMN IF NOT EXISTS analysis_mode VARCHAR(20),
    ADD COLUMN IF NOT EXISTS analysis_error TEXT;

CREATE TABLE IF NOT EXISTS processed_kafka_events (
    event_id VARCHAR(64) PRIMARY KEY,
    topic VARCHAR(100) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
