# GrappleESL

A multi-company administration and product management application for electronic shelf labels (ESLs). The backend is a Java 21 / Spring Boot 4 modular monolith. The frontend is React and TypeScript with Vite.

Client requirements, scope and integration assumptions are recorded in [AGENTS.md](AGENTS.md).

## Current implementation

- Admin dashboard for creating companies, creating multiple stores per company and editing store settings.
- A unique Vusion API URL is configured per store. The shared subscription key is configured centrally in the Java backend.
- Store-scoped product catalogue, individual product creation/editing and CSV import.
- Dynamic CSV fields, including additional and reordered columns. Accepted partial updates merge fields by item code.
- Vendor adapter sends a POST with the original CSV bytes and the Ocp-Apim-Subscription-Key header. Mock and live modes are selected on the backend, never by the browser.
- JWT authentication, database-backed sessions and store/company access checks.
- Audit records for sign-in/out, company/store changes and each CSV/product submission. HTTP status and response body are captured when the integration provides them.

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
│       ├── integration/              Vusion HTTP adapter and mock adapter
│       ├── audit/                    Audit service and persistence
│       ├── common/                   Shared API contracts and errors
│       └── config/                   Local seed and migration support
│   ├── src/main/resources/db/migration/  Flyway SQL migrations
│   └── src/test/                     Java tests
├── frontend/
│   ├── src/features/                 React feature modules
│   ├── src/shared/                   API client and CSV preview
│   └── public/                       Synthetic sample and extended sample CSV
└── scripts/migrate-legacy.py          One-time migration from the old local demo
```

## Run locally

Requires Java 21+, Maven, Node.js 22.13+ and npm.

Terminal 1 — backend:

```bash
cd backend
mvn spring-boot:run
```

The backend listens on http://127.0.0.1:8080. Local mode uses a persistent H2 database at backend/.local/grappleesl.mv.db. Flyway applies migrations automatically. The local profile creates demo accounts on first startup and writes credentials to backend/.local/credentials.json (ignored by Git). Previously migrated local login accounts retain their passwords. A fresh database uses the new GrappleESL demo email domain.

Terminal 2 — frontend, from the project root:

```bash
npm --prefix frontend ci
npm start
```

Open http://127.0.0.1:8895. Vite proxies /api to the Spring Boot backend. To change the frontend port, use `npm start -- --port 8896`. The backend base address is configurable through `GRAPPLE_ESL_BACKEND_URL`.

## CSV integration

Mock mode is the local default, so the demo can safely exercise success and rejection without contacting Vusion.

When the vendor test store is approved for live uploads, start the backend with the shared API key set as a private environment variable. The following example prompts without putting the value in shell history:

```bash
cd backend
read -s GRAPPLE_ESL_VUSION_API_KEY
export GRAPPLE_ESL_VUSION_API_KEY
GRAPPLE_ESL_VUSION_MODE=live mvn spring-boot:run
```

Configure the store endpoint in Companies & stores. Fresh installations have synthetic demo stores with no live API URLs. The migrated local database preserves its already-configured store endpoint.

| Variable | Purpose | Default |
| --- | --- | --- |
| GRAPPLE_ESL_VUSION_MODE | mock or live adapter | mock |
| GRAPPLE_ESL_VUSION_API_KEY | Shared subscription key | unset |
| GRAPPLE_ESL_VUSION_CONTENT_TYPE | POST content type | application/octet-stream |
| GRAPPLE_ESL_VUSION_HOST | Allowed vendor hostname | api-eu.vusion.io |
| GRAPPLE_ESL_VUSION_TIMEOUT | Request timeout (seconds) | 30 |

The adapter forwards the uploaded file as a raw byte body, preserving the original CSV. HTTP 2xx indicates API acceptance; 4xx indicates rejection; 5xx and transport failures are recorded as unknown. API acceptance does not verify physical device synchronization. The vendor's exact content type and partial-update/replacement semantics still need confirmation from the client's Postman collection before production use.

## API

- POST /api/auth/login
- POST /api/auth/logout
- GET /api/workspace
- POST /api/companies
- POST /api/companies/{companyId}/stores
- PUT /api/stores/{storeId}
- POST /api/stores/{storeId}/products — create product from dynamic fields.
- PUT /api/stores/{storeId}/products/{itemCode} — update product fields.
- POST /api/stores/{storeId}/products/import — multipart CSV and mock outcome. The Java service forwards raw bytes to Vusion. Individual product forms are converted into CSV by the backend.

JWT sessions use an HttpOnly, SameSite cookie. The backend verifies the token and checks current database permissions on each request. Customer accounts are scoped to their company and optional assigned store; the seeded central administrator manages all companies. Because the client's existing authentication system is not yet confirmed, external identity integration remains a later phase.

## Database and production direction

The local profile uses H2. The prod profile uses PostgreSQL through GRAPPLE_ESL_DB_URL, GRAPPLE_ESL_DB_USER and GRAPPLE_ESL_DB_PASSWORD. Set GRAPPLE_ESL_JWT_SECRET in production and provision authorized users before exposing the service. Secrets and local data are ignored by Git.

## Checks

```bash
mvn -f backend/pom.xml test
npm --prefix frontend run build
```

The Vusion adapter tests use an HTTP stub on loopback to verify the POST method, exact CSV bytes, subscription-key header, store-specific URLs and response capture. No test uploads reach VusionCloud.

The committed CSV fixtures are synthetic. Client-provided CSV files, actual store URLs and original client-specific requirements are kept in the ignored backend/.local directory when available.
