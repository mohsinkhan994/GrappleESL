ALTER TABLE companies
    ADD COLUMN trade_name_arabic VARCHAR(200),
    ADD COLUMN commercial_registration_number VARCHAR(50) UNIQUE,
    ADD COLUMN commercial_permit_number VARCHAR(50),
    ADD COLUMN establishment_id VARCHAR(50),
    ADD COLUMN legal_form VARCHAR(100),
    ADD COLUMN business_activity VARCHAR(500),
    ADD COLUMN registration_date DATE,
    ADD COLUMN registration_expiry_date DATE,
    ADD COLUMN capital_qar NUMERIC(17,2) CHECK (capital_qar >= 0),
    ADD COLUMN registered_address VARCHAR(500),
    ADD COLUMN contact_email VARCHAR(254),
    ADD COLUMN contact_phone VARCHAR(40),
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN updated VARCHAR(40);

UPDATE companies SET updated = created;
ALTER TABLE companies ALTER COLUMN updated SET NOT NULL;
ALTER TABLE companies ADD CONSTRAINT company_registration_dates_valid
    CHECK (registration_expiry_date IS NULL OR registration_date IS NULL OR registration_expiry_date >= registration_date);
