# GrappleESL — project instructions

## Client requirements

- Application name: **GrappleESL**.
- A central admin panel creates companies. A company can contain multiple stores.
- A store can contain multiple products. Product management must support creating and updating product details.
- Product fields are dynamic: CSV headers determine the available fields and additional columns must appear in the catalogue and editor.
- Product management includes CSV integration with the third-party VusionCloud API.
- Each store has its own unique API URL; all stores use the same API subscription key.
- The client's current Postman workflow uses API Key authentication and POSTs a CSV to the store-specific API URL. Capture the HTTP status and response to distinguish accepted, rejected and uncertain submissions.
- Keep an audit trail of CSV uploads and individual product creation/updates, including actor, company, store, action, time and result. Record failed imports and preserve existing audit history. Authentication and company/store management actions are excluded from product activity.
- Backend is Java Spring Boot. Frontend is React and TypeScript. PostgreSQL is the only active application database; use the Compose PostgreSQL service for local development. Use a modular monolith with clear feature packages, service and repository layers, dependency injection, typed DTOs, database migrations, validation and tests for integration behavior.

## Frontend design

- Use React/TypeScript with Tailwind CSS and shadcn/ui components, Geist typography, and the GrappleESL logo. The default Space Black graphite theme has muted teal accents, with a warm silver light option and a collapsible navigation sidebar. Preserve all existing product publishing and management flows.

## Current priority

CSV upload and third-party integration are working. Current priority is company management, followed by store and user management. Preserve the existing dynamic product management and JWT access controls.

## Company registration

- Capture Qatar trade name (English and Arabic), commercial registration number, commercial permit number, establishment registration number, legal form, business activities, registration/expiry dates, capital in QAR, registered address and business contact details. Registration fields are optional while onboarding existing companies; trade name is required and a supplied CR number is unique.
- Company status is an application access control. Deactivation revokes customer sessions and blocks sign-in and new product submission; administrators may inspect company history and reactivate it. Company administration continues to enforce permissions and validation.

## Integration contract

- Store endpoint pattern: https://api-eu.vusion.io/vcloud/v1/stores/<store-id>/items/files/<filename>.csv. Actual customer URLs and CSV data belong in private local configuration.
- Header: Ocp-Apim-Subscription-Key. The shared key belongs in server-side configuration, never frontend code, source, logs or this file.
- Method: POST. Postman uses a raw binary CSV body. The backend sends the exact uploaded bytes with configurable Content-Type application/octet-stream.
- HTTP 200 returns a correlationId. Automatically verify asynchronous processing with GET /vcloud/v1/stores/<store-id>/events/<correlationId>; persist record status, counts, timing and rejection reasons. Record-level processing failure takes precedence over event-level success. Activity logs and dashboard show the verified processing outcome alongside the original HTTP receipt. Retry only read-only status checks, and stop scheduled checks when terminal or exhausted.
- Runtime sends actual POST requests to store-specific Vusion URLs. Automated gateway tests use a local HTTP stub without contacting the vendor.
- Persist an audit attempt before contacting the vendor. Only merge product data on an accepted response. Record HTTP status and response body. Transport timeouts/ambiguous results are unknown and must not be automatically retried.
- The vendor's partial-update/full-replacement behavior and device-level confirmation are still unverified. Local catalogue merges supplied fields by item code and preserves absent fields.

## Open items for later phases

- Confirm the exact Postman content type/body format, successful response payload, store URL rules, and whether imports replace the full catalogue or merge items.
- Confirm the customer's existing identity/SSO system and company/store user membership model.
- Confirm production deployment and the desired storage/retention policy for historical CSV files.
