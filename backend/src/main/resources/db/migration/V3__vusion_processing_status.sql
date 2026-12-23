ALTER TABLE audit_logs
    ADD COLUMN target_api_url VARCHAR(2048),
    ADD COLUMN processing_status VARCHAR(40),
    ADD COLUMN processing_result TEXT,
    ADD COLUMN processing_checked_at TIMESTAMPTZ,
    ADD COLUMN processing_check_error TEXT,
    ADD COLUMN processing_next_check_at TIMESTAMPTZ,
    ADD COLUMN processing_attempts INTEGER NOT NULL DEFAULT 0;

UPDATE audit_logs
SET processing_status = 'Processing', processing_next_check_at = CURRENT_TIMESTAMP
WHERE mode = 'live' AND http_status BETWEEN 200 AND 299
    AND response_body LIKE '%"correlationId"%';

UPDATE audit_logs
SET processing_status = 'Status unavailable'
WHERE mode = 'live' AND http_status BETWEEN 200 AND 299 AND processing_status IS NULL;

CREATE INDEX audit_processing_due_idx ON audit_logs(processing_next_check_at)
    WHERE processing_next_check_at IS NOT NULL;
