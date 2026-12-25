# GrappleESL — project instructions

## Client requirements

- Application name: **GrappleESL**.
- A central admin panel creates companies. A company can contain multiple stores.
- A store can contain multiple products. Product management must support creating and updating product details.
- CSV headers determine the available catalogue fields. Product forms use the client’s Vusion template to publish changes.
- Product management includes CSV integration with the third-party VusionCloud API.
- Each store has its own unique API URL and exclusive normalized Vusion store identifier; all stores use the same API subscription key. Duplicate legacy assignments must be corrected before publishing.
- The client's current Postman workflow uses API Key authentication and POSTs a CSV to the store-specific API URL. Capture the HTTP status and response to distinguish accepted, rejected and uncertain submissions.
- Keep an audit trail of CSV uploads and individual product creation/updates, including actor, company, store, action, time and result. Record failed imports and preserve existing audit history. Authentication and company/store management actions are excluded from product activity.
- Backend is Java Spring Boot. Frontend is React and TypeScript. PostgreSQL is the only active application database; use the Compose PostgreSQL service for local development. Use a modular monolith with clear feature packages, service and repository layers, dependency injection, typed DTOs, database migrations, validation and tests for integration behavior.

## Frontend design

- Use React/TypeScript with Tailwind CSS and shadcn/ui components, Geist typography, and the GrappleESL logo. The default Space Black graphite theme has muted teal accents, with a warm silver light option and a collapsible navigation sidebar. Preserve all existing product publishing and management flows.

- Offer English and Arabic in the web interface. Persist the language preference and mirror the interface for right-to-left Arabic. Keep integration fields, customer data, and raw vendor responses in their original form.

## Current priority

CSV upload and third-party integration are working. Current priority is company management, followed by store and user management. Preserve the existing dynamic product management and JWT access controls. Reset the frontend workspace on logout, session expiry and session changes. Bind browser requests to their current session, throttle public authentication requests, and use secure cookies for HTTPS deployments. Spreadsheet exports neutralize formula-like cells; Vusion uploads retain their original bytes. Use bounded server-side catalogue and audit pages, dashboard aggregates, scoped status monitoring, and batched catalogue writes. Explicit exports retain the full selected data. Product forms publish the 11 columns in the client’s Vusion template, in template order. The catalogue preserves extra imported fields. CSV preview and publishing share the backend parser; preview is read-only and records no product activity. Authenticate the current account once per request and pass it to controllers for scoped authorization.

## Company registration

- Capture Qatar trade name (English and Arabic), commercial registration number, commercial permit number, establishment registration number, legal form, business activities, registration/expiry dates, capital in QAR, registered address and business contact details. Registration fields are optional while onboarding existing companies; trade name is required and a supplied CR number is unique.
- Company administrators can self-register their company with trade name, CR number, address, phone, and administrator credentials. Registrations start pending and only the Super Admin can approve or reject them. Existing companies default to approved; approved companies can be suspended or reactivated. Only Super Admin may release a rejected registration without stores, preserving the historical application and disabled accounts while freeing name, CR and email for a new registration.
- Access is tenant-scoped: Super Admin manages all companies and accounts; Company Admin manages their company, stores, and store users; Store Manager manages products in their assigned store; Viewer has read-only product and activity access in their assigned store or company. Legacy customer accounts retain their existing scope. Employee accounts are created by administrators for the demo; email invitations are deferred.
- Only Super Admin may configure Vusion API URLs because the shared key can access multiple stores. Company Admins can create and rename their stores before endpoints are assigned.
- Company status is an application access control. Deactivation revokes customer sessions and blocks sign-in and new product submission; administrators may inspect company history and reactivate it. Company administration continues to enforce permissions and validation.

## Integration contract

- Store endpoint pattern: https://api-eu.vusion.io/vcloud/v1/stores/<store-id>/items/files/<filename>.csv. Actual customer URLs and CSV data belong in private local configuration.
- Header: Ocp-Apim-Subscription-Key. The shared key belongs in server-side configuration, never frontend code, source, logs or this file.
- Method: POST. Postman uses a raw binary CSV body. The backend sends the exact uploaded bytes with configurable Content-Type application/octet-stream.
- HTTP 200 returns a correlationId. Automatically verify asynchronous processing with GET /vcloud/v1/stores/<store-id>/events/<correlationId>; persist record status, counts, timing and rejection reasons. Record-level processing failure takes precedence over event-level success. Activity logs and dashboard show the verified processing outcome alongside the original HTTP receipt. Retry only read-only status checks, and stop scheduled checks when terminal or exhausted.
- Runtime sends actual POST requests to store-specific Vusion URLs. Automated gateway tests use a local HTTP stub without contacting the vendor.
- Persist an audit attempt and staged product rows before contacting the vendor. Permit one unresolved submission per store. Merge product data only after Vusion confirms every submitted record, atomically with the processing result. Record receipt and outcome separately. Transport timeouts, missing receipts, exhausted checks, partial imports and uncertain results require reconciliation; never automatically resend CSVs. Company Admins and Super Admins can document a manual reconciliation. Historical pre-staging catalogue values cannot be verified retrospectively.
- The vendor's partial-update/full-replacement behavior and device-level confirmation are still unverified. Local catalogue merges supplied fields by item code, preserves absent fields and resolves dynamic column names case-insensitively while retaining established spelling.

## Open items for later phases

- Confirm the exact Postman content type/body format, successful response payload, store URL rules, and whether imports replace the full catalogue or merge items.
- Confirm the customer's existing identity/SSO system and company/store user membership model.
- Confirm production deployment and the desired storage/retention policy for historical CSV files.
