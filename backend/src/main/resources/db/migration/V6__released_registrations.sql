ALTER TABLE companies DROP CONSTRAINT company_registration_status_valid;
ALTER TABLE companies ADD CONSTRAINT company_registration_status_valid
    CHECK (registration_status IN ('pending','approved','rejected','released') AND (registration_status='approved' OR NOT active));
ALTER TABLE companies DROP CONSTRAINT companies_name_key;
ALTER TABLE companies DROP CONSTRAINT companies_commercial_registration_number_key;
CREATE UNIQUE INDEX companies_reserved_name_idx ON companies(name) WHERE registration_status<>'released';
CREATE UNIQUE INDEX companies_reserved_cr_idx ON companies(commercial_registration_number) WHERE registration_status<>'released';

ALTER TABLE users ADD COLUMN registration_released BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD CONSTRAINT users_released_disabled CHECK (NOT registration_released OR disabled);
ALTER TABLE users DROP CONSTRAINT users_email_key;
CREATE UNIQUE INDEX users_reserved_email_idx ON users(email) WHERE NOT registration_released;
