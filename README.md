# GrappleESL

A multi-company administration and product management application for electronic shelf labels (ESLs). The backend is a Java 21 / Spring Boot 4 modular monolith. The frontend is React and TypeScript with Vite, Tailwind CSS and shadcn/ui. It uses Geist typography and a graphite/teal theme with user-selectable dark and light appearances.

Client requirements, scope and integration assumptions are recorded in [AGENTS.md](AGENTS.md).

## Current implementation

- Admin dashboard for creating companies, creating multiple stores per company and editing store settings.
- A unique Vusion API URL is configured per store. The shared subscription key is configured centrally in the Java backend.
- Store-scoped product catalogue, individual product creation/editing and CSV import.
- Dynamic CSV fields, including additional and reordered columns. Verified updates merge fields by item code.
- Vendor adapter sends a POST with the original CSV bytes and the Ocp-Apim-Subscription-Key header. The backend performs live submissions.
- JWT authentication, database-backed sessions and store/company access checks.
- Audit records for CSV uploads and product create/update submissions, including failures. HTTP status and response body are captured when the integration provides them.

## Layout

```text
GrappleESL/
├── AGENTS.md                         Client requirements and priorities
├── backend/
│   ├── pom.xml
│   └── src/main/java/com/grapple/esl/
│       ├── auth/                     JWT, user repository, security and access checks
│       ├── company/                  Company management and administration API
│       ├── store/                    Store data and API URLs
│       ├── product/                  Product service, CSV parser and persistence
│       ├── integration/              Vusion HTTP adapter
│       ├── audit/                    Audit service and persistence
│       ├── common/                   Shared API contracts and errors
│       └── config/                   Local seed and migration support
│   ├── src/main/resources/db/migration/  Flyway SQL migrations
│   └── src/test/                     Java tests
├── frontend/
│   ├── src/features/                 React feature modules
│   ├── src/shared/                   API client and CSV export helpers
│   └── public/                       Synthetic sample and extended sample CSV
└── scripts/migrate-legacy.py          One-time migration from the old local demo
```

## Run locally with Docker Compose

Docker Desktop (or Docker Engine with Compose) is required. Compose runs PostgreSQL, the Java backend and the React frontend served through Nginx. Nginx forwards `/api` to the backend on the private Compose network.

From the project root, initialize the ignored local environment (safe to rerun):

```bash
python3 scripts/setup-docker-env.py
docker compose up --build -d
```

| Service | Address |
| --- | --- |
| Frontend | http://localhost:8895 |
| Backend API | http://localhost:8080 |
| Backend readiness | http://localhost:8080/api/health |
| PostgreSQL | localhost:5432 |

The database name, user and private password are configured in `.env`. PostgreSQL stores its data in the named Docker volume `grappleesl_postgres-data`. The backend bind-mounts `backend/.local` for local account credentials, JWT signing key and one-time migration files. Flyway applies schema migrations automatically.

The local profile creates demo accounts on first startup and writes credentials to `backend/.local/credentials.json` (ignored by Git). Migrated login accounts retain their passwords. A fresh database uses the GrappleESL demo email domain.

```bash
docker compose ps
docker compose logs -f backend
docker compose down
```

The PostgreSQL volume survives `docker compose down`. Avoid `docker compose down -v` unless you intend to delete the database. All published ports are bound to loopback by default.

## Develop without rebuilding the application containers

Java 21+, Maven, Node.js 22.13+ and npm are required. Keep PostgreSQL running in Docker:

```bash
python3 scripts/setup-docker-env.py
docker compose up -d postgres
```

Terminal 1 — backend, from the project root:

```bash
set -a
source .env
set +a
export GRAPPLE_ESL_DB_URL="jdbc:postgresql://127.0.0.1:${GRAPPLE_ESL_DB_PORT:-5432}/${GRAPPLE_ESL_DB_NAME:-grappleesl}"
cd backend
mvn spring-boot:run
```

Terminal 2 — frontend, from the project root:

```bash
npm --prefix frontend ci
npm start
```

If the application containers are already running, stop `frontend` and `backend` first so the local development processes can use their ports. Both modes use the same PostgreSQL database.

## Migration from the earlier H2 demo

The active application uses PostgreSQL exclusively. To migrate an older H2 project, stop its backend and run `python3 scripts/migrate-h2-to-postgres.py` (pass `--h2-driver /path/to/h2.jar` if necessary). The read-only exporter preserves companies, stores, account hashes, products and audit records in the ignored `backend/.local/postgres-import.json` file. The first local Spring Boot startup imports that snapshot into an empty PostgreSQL database. Old sessions are intentionally not migrated; sign in again after migration.

## Company management

Sign in as the central administrator and open Companies. Register, search, view, edit, activate or deactivate companies. Each profile includes trade names in English and Arabic, Qatar commercial registration (CR), commercial permit and establishment registration numbers, legal form, business activities, CR validity dates, registered capital in QAR, registered address and business contacts. Only the trade name is mandatory during onboarding; when provided, the CR number must be unique. Deactivation suspends customer access and publishing and revokes existing customer sessions. Product activity is recorded independently from the company directory.

Super Admins can release rejected registrations that have no stores. Released applications and their disabled accounts remain visible as history, while company name, CR number and email can be used for a fresh registration and approval.

The initial field selection is based on the [Qatar Ministry of Commerce and Industry commercial register amendment form](https://www.moci.gov.qa/wp-content/uploads/2022/06/Application-to-mark-a-commercial-register_en.pdf) and [Qatar Single Window investor information](https://investor.sw.gov.qa/wps/portal/investors/information-center/). The company profile records the details supplied by the administrator; further registration requirements can be confirmed with the client.

## CSV integration

CSV uploads and individual product publishes send real POST requests to Vusion. Set the shared subscription key in your private `.env` file using `GRAPPLE_ESL_VUSION_API_KEY`, then recreate the backend:

```bash
docker compose up -d --force-recreate backend
```

Previous simulated submissions remain in the audit history and are marked as such.

Configure the store endpoint in Companies & stores. Fresh installations have synthetic demo stores with no live API URLs. The migrated local database preserves its already-configured store endpoint.

| Variable | Purpose | Default |
| --- | --- | --- |
| GRAPPLE_ESL_VUSION_API_KEY | Shared subscription key | unset |
| GRAPPLE_ESL_VUSION_CONTENT_TYPE | POST content type | application/octet-stream |
| GRAPPLE_ESL_VUSION_HOST | Allowed vendor hostname | api-eu.vusion.io |
| GRAPPLE_ESL_VUSION_TIMEOUT | Request timeout (seconds) | 30 |

The adapter forwards the uploaded file as a raw byte body, preserving the original CSV. Configured URLs must use the VCloud items/files CSV route. A normalized Vusion store identifier can be assigned to only one GrappleESL store; even legacy duplicates block publishing until corrected. Catalogue and activity-log exports neutralize spreadsheet formula-like cells for human use. The original source CSV remains the file to use when exact values must be preserved. HTTP 2xx indicates API acceptance; 4xx indicates rejection; 5xx and transport failures are recorded as unknown. HTTP 200 returns a correlation ID. The backend automatically checks the existing event and persists the processing result, valid and invalid line counts, rejection reasons and timing. Activity logs and dashboard refresh automatically. You may also open a submission and select Check Vusion status to refresh it on demand. No CSV is resent by a status lookup. A successful POST reserves the store and stages catalogue changes. Only a verified full processing result applies those changes; rejected imports leave the catalogue unchanged. Partial, interrupted or uncertain submissions require a documented Company Admin or Super Admin reconciliation in the activity-log details before another submission to that store. Confirm full application in Vusion before manually applying rows; partial results can only be released without changing the saved catalogue. Historical pre-staging catalogue values cannot be retroactively verified. API acceptance does not verify physical device synchronization. The client's Postman request uses a binary CSV body. The content type is configurable; partial-update/replacement semantics still need confirmation before production use.

## API

- POST /api/auth/login
- POST /api/auth/logout
- POST /api/auth/password — change your password using your current password and end all sessions.
- POST /api/audit/{id}/reconcile — record manual verification or release an uncertain product submission.
- GET /api/workspace?compact=true — account, companies and stores without full catalogue or history (the original `/api/workspace` response remains compatible).
- GET /api/workspace/overview?zone=Asia/Qatar — dashboard totals, seven-day activity and recent logs.
- GET /api/products/page and /api/products/metadata — store-scoped product search, sorting, pagination and dynamic columns.
- GET /api/products/export?store=... — full selected catalogue for explicit export.
- GET /api/audit/page and /api/audit/monitor — paginated, filtered audit records and lightweight submission monitoring. The original `/api/audit` supports optional filters for full exports.
- GET /api/audit/{id} — scoped audit record.
- POST /api/companies — register a company with Qatar commercial registration details.
- PUT /api/companies/{id} — update registration and contact details.
- PATCH /api/companies/{id}/status — activate or deactivate company access.
- POST /api/companies/{companyId}/stores
- PUT /api/stores/{storeId}
- POST /api/stores/{storeId}/products — create product from dynamic fields.
- PUT /api/stores/{storeId}/products/{itemCode} — update product fields.
- POST /api/products/preview — validates a multipart CSV using the same parser as publishing, returning the first ten rows, dynamic headers and total count.
- POST /api/stores/{storeId}/products/import — multipart CSV. The Java service forwards raw bytes to Vusion. Individual product forms are converted into a one-row CSV using the 11 columns and order in the client’s Vusion template. The catalogue still shows extra fields from earlier imports.

JWT sessions use an HttpOnly, SameSite cookie. Public login and registration have bounded per-address and application-wide request limits plus a concurrency limit. The browser binds requests to the authenticated session and resets its workspace when the session changes or expires. The backend verifies the token and loads the current authenticated account once per request. Controllers use that account and enforce the existing store and company access checks. Customer accounts are scoped to their company and optional assigned store; the seeded central administrator manages all companies. Because the client's existing authentication system is not yet confirmed, external identity integration remains a later phase.

## Production deployment

Use `compose.prod.yaml` on the client server. It runs Spring Boot with the `prod` profile, uses a dedicated PostgreSQL volume, and publishes only the frontend on loopback. Keep `compose.yaml` for local development and its demo data.

1. Copy `.env.example` to `.env.production`. Set a new PostgreSQL password, a JWT secret of at least 32 bytes, and `GRAPPLE_ESL_PUBLIC_ORIGIN` to the public frontend HTTPS origin without a path. Configure the shared Vusion key if publishing is required.
2. Set `GRAPPLE_ESL_INITIAL_ADMIN_NAME` and `GRAPPLE_ESL_INITIAL_ADMIN_EMAIL` in `.env.production`. Store the initial password (12–128 characters) in a private file and set `GRAPPLE_ESL_INITIAL_ADMIN_PASSWORD_FILE` to its path. Keep the parent directory private and make the file readable by the setup container's UID 10001. The default path is `./.env.bootstrap-password`.
3. Run the provisioning job, then start the application.

   ```bash
   docker compose --env-file .env.production -f compose.prod.yaml run --build --rm admin-setup
   docker compose --env-file .env.production -f compose.prod.yaml up -d --build
   ```

4. Once setup succeeds, remove the initial password file and the three initial-admin settings from `.env.production`. The setup job exits after provisioning. Rerunning it keeps the existing Super Admin and their password.
5. Configure the host's HTTPS reverse proxy to forward the frontend origin to `127.0.0.1:8895` (or your configured frontend port), preserving the public Host. Review `GRAPPLE_ESL_TRUSTED_PROXIES` for the deployment. Enable shared ingress rate limits if running multiple backend replicas.

Users can open **Change password** from the key icon in their account header. Saving requires their current password, signs them out, and revokes their sessions on other devices. Password changes are outside the product activity log.

For a deployment without Compose, set `GRAPPLE_ESL_DB_URL`, `GRAPPLE_ESL_DB_USER` and `GRAPPLE_ESL_DB_PASSWORD`. Run the same application once with the `prod,provision-admin` profiles and the initial-admin settings, then run it normally with `prod`.

## Checks

```bash
mvn -f backend/pom.xml test
npm --prefix frontend run build
npm --prefix frontend test
```

The normal UI loads 50 products or audit records per page (API pages are capped at 200). Search and sort are applied across the selected dataset, while dynamic columns cover all products in that scope. Product batches load existing product records together and perform batched upserts within the existing verified-submission transaction. Natural numeric sorting uses PostgreSQL ICU collation, supported by the Compose PostgreSQL 17 image. Vusion status checks use four workers with a bounded queue. Scheduled checks take one due submission per store per batch, and overlapping checks for the same audit record share a result within one backend instance. Explicit CSV exports retrieve the complete selected or filtered data; ordinary navigation and polling do not retrieve the full history.

The PostgreSQL submission, security, catalogue and production workflow tests run against a separate test database using `GRAPPLE_ESL_TEST_DB_URL`, `GRAPPLE_ESL_TEST_DB_USER` and `GRAPPLE_ESL_TEST_DB_PASSWORD` and isolated schemas. [GitHub Actions](.github/workflows/ci.yml) supplies PostgreSQL 17 and checks the frontend build and tests on pushes and pull requests. The Vusion adapter and production workflow tests use an HTTP stub on loopback to verify the POST method, exact CSV bytes, subscription-key header, store-specific URLs and response capture. No test uploads reach VusionCloud.

The committed CSV fixtures are synthetic. Client-provided CSV files, actual store URLs and original client-specific requirements are kept in the ignored backend/.local directory when available.
