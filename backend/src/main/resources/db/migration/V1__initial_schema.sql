CREATE TABLE companies (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(200) NOT NULL UNIQUE,
    created VARCHAR(40) NOT NULL
);
CREATE TABLE stores (
    id VARCHAR(120) PRIMARY KEY,
    company_id VARCHAR(64) NOT NULL REFERENCES companies(id),
    name VARCHAR(200) NOT NULL,
    api_url VARCHAR(2048) UNIQUE,
    created VARCHAR(40) NOT NULL,
    UNIQUE (company_id, name)
);
CREATE TABLE users (
    id VARCHAR(64) PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    initials VARCHAR(10) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('admin','customer')),
    company_id VARCHAR(64) REFERENCES companies(id),
    store_id VARCHAR(120) REFERENCES stores(id),
    password_hash VARCHAR(512) NOT NULL,
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    failed_attempts INTEGER NOT NULL DEFAULT 0,
    locked_until BIGINT NOT NULL DEFAULT 0,
    CHECK (role = 'admin' OR company_id IS NOT NULL)
);
CREATE TABLE auth_sessions (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL REFERENCES users(id),
    expires_at BIGINT NOT NULL
);
CREATE INDEX auth_sessions_user_idx ON auth_sessions(user_id);
CREATE TABLE products (
    store_id VARCHAR(120) NOT NULL REFERENCES stores(id),
    code VARCHAR(250) NOT NULL,
    fields TEXT NOT NULL,
    updated VARCHAR(40) NOT NULL,
    PRIMARY KEY (store_id, code)
);
CREATE TABLE audit_logs (
    id VARCHAR(64) PRIMARY KEY,
    company_id VARCHAR(64) REFERENCES companies(id),
    store_id VARCHAR(120) REFERENCES stores(id),
    customer VARCHAR(200) NOT NULL,
    actor VARCHAR(200) NOT NULL,
    actual_user VARCHAR(254) NOT NULL,
    filename VARCHAR(255) NOT NULL,
    product_count INTEGER NOT NULL,
    status VARCHAR(40) NOT NULL,
    created VARCHAR(40) NOT NULL,
    response TEXT NOT NULL,
    source VARCHAR(80) NOT NULL,
    http_status INTEGER,
    response_body TEXT,
    mode VARCHAR(20)
);
CREATE INDEX audit_store_date_idx ON audit_logs(store_id, created);
CREATE TABLE app_metadata ( id VARCHAR(100) PRIMARY KEY );
