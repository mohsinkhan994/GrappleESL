ALTER TABLE audit_logs
    ADD COLUMN catalogue_status VARCHAR(24),
    ADD COLUMN catalogue_note TEXT,
    ADD COLUMN pending_rows TEXT,
    ADD COLUMN dispatch_deadline TIMESTAMPTZ,
    ADD CONSTRAINT catalogue_status_valid CHECK (catalogue_status IN ('pending','applied','unchanged','review','released'));

CREATE UNIQUE INDEX audit_one_unresolved_store_idx ON audit_logs(store_id)
    WHERE catalogue_status IN ('pending','review');

-- Historical submissions predate staging; their existing catalogue cannot be reconstructed from receipts.
UPDATE audit_logs
SET status='Unknown', response=response || ' Previous submission was interrupted; verify its outcome in Vusion before retrying.'
WHERE mode='live' AND status='Pending' AND http_status IS NULL;
