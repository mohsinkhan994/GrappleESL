ALTER TABLE companies ADD COLUMN registration_status VARCHAR(20) NOT NULL DEFAULT 'approved';
ALTER TABLE companies ADD CONSTRAINT company_registration_status_valid
    CHECK (registration_status IN ('pending', 'approved', 'rejected') AND (registration_status = 'approved' OR NOT active));
ALTER TABLE companies ADD COLUMN reviewed_by VARCHAR(64) REFERENCES users(id);
ALTER TABLE companies ADD COLUMN reviewed_at VARCHAR(40);
ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('admin', 'customer', 'company_admin', 'store_manager', 'viewer'));
ALTER TABLE users ADD CONSTRAINT users_new_role_scope CHECK (
    (role <> 'company_admin' OR store_id IS NULL) AND (role <> 'store_manager' OR store_id IS NOT NULL)
);
