# GrappleESL — project instructions

## Client requirements

- Application name: **GrappleESL**.
- A central admin panel creates companies. A company can contain multiple stores.
- A store can contain multiple products. Product management must support creating and updating product details.
- Product fields are dynamic: CSV headers determine the available fields and additional columns must appear in the catalogue and editor.
- Product management includes CSV integration with the third-party VusionCloud API.
- Each store has its own unique API URL; all stores use the same API subscription key.
- The client's current Postman workflow uses API Key authentication and POSTs a CSV to the store-specific API URL. Capture the HTTP status and response to distinguish accepted, rejected and uncertain submissions.
- Keep an audit trail of state-changing actions, including actor, company, store, action, time and result. Record failed imports and preserve existing audit history.
- Backend is Java Spring Boot. Frontend is React and TypeScript. Use a modular monolith with clear feature packages, service and repository layers, dependency injection, typed DTOs, database migrations, validation and tests for integration behavior.

## Current priority

Implement CSV upload and third-party integration first. Company/store management is the prerequisite for resolving the correct store endpoint. Preserve the existing dynamic product management and JWT access controls.

## Integration contract

- Store endpoint pattern: https://api-eu.vusion.io/vcloud/v1/stores/<store-id>/items/files/<filename>.csv. Actual customer URLs and CSV data belong in private local configuration.
- Header: Ocp-Apim-Subscription-Key. The shared key belongs in server-side configuration, never frontend code, source, logs or this file.
- Method: POST. The demo assumes a raw binary CSV body with Content-Type application/octet-stream, configurable if the client's Postman request confirms another format.
- Default local mode is mock. Live mode must be explicitly configured; automated tests use a local stub, not the vendor.
- Persist an audit attempt before contacting the vendor. Only merge product data on an accepted response. Record HTTP status and response body. Transport timeouts/ambiguous results are unknown and must not be automatically retried.
- The vendor's partial-update/full-replacement behavior and device-level confirmation are still unverified. Local catalogue merges supplied fields by item code and preserves absent fields.

## Open items for later phases

- Confirm the exact Postman content type/body format, successful response payload, store URL rules, and whether imports replace the full catalogue or merge items.
- Confirm the customer's existing identity/SSO system and company/store user membership model.
- Confirm production deployment and the desired storage/retention policy for historical CSV files.
