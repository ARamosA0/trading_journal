# Repository Instructions

## Layout

- `Backend/` is the Spring Boot 4 application; the entrypoint is `com.portfolio.portfolio.PortfolioApplication`, with controllers, services, JWT security, and JPA entities under `src/main/java`.
- Backend structure: `src/main/java/com/portfolio/portfolio/controller` exposes HTTP endpoints, `service` contains application logic, `repository` contains JPA access, `entity` contains persistence/domain models, `dto` contains API payloads, and `security` plus `config` contain authentication and infrastructure configuration. Trade history import lives in `service/tradeimport`, with one adapter per supported provider and a shared CSV/Excel file reader. Price alerts live in `PriceAlertService`/`PriceAlertController`, get prices from the public Bitget API through `PriceAlertMarketPoller` and `service/marketdata/BitgetMarketDataClient`, and notify the browser through an in-memory SSE stream. Backend tests are under `src/test` and runtime configuration is under `src/main/resources`.
- Backend authentication support also lives in `message/MessageCatalog.java`, which is the single source of truth for error/success codes and Spanish/English text. `dto/ApiMessage.java` is the common message response shape; `dto/AuthResponse.java` also carries `code`, `message`, and `type` on successful authentication responses.
- `Frontend/` is a Vite React 19 + TypeScript app; `src/main.tsx` mounts the app and `src/router/AppRouter.tsx` defines the public and journal routes.
- Frontend structure: `src/api` owns Axios clients, `authContext` owns authentication state, `router` owns routes, `page` owns screens (including `page/journal`), `layouts` owns shared page shells, `component` owns reusable UI and charts, `hook` owns custom hooks, and `assets` owns static images/icons.
- Journal UI structure: `page/journal` contains `Dashboard`, `Journal`, `OpenTrades`, `Accounts`, `Profile`, and `Tools`; `component/journal/NewTradeDialog.tsx` is the reusable new-trade form; `layouts/JournalLayout.tsx`, `layouts/JournalHeader.tsx`, and `component/Sidebar.tsx` own the responsive shell/navigation.
- `schema.sql` is a database reference. The running backend currently uses Hibernate `ddl-auto=update`, not a migration runner.

## Architecture

- The current application is a single backend with a separate frontend; `docker-compose.yaml` provides development and production-like local profiles, not the production AWS deployment model.
- Keep backend domain boundaries explicit in controllers, services, repositories, DTOs, and entities. For future microservices, split by business domain rather than by technical layer, and avoid cross-domain entity/repository imports.
- Treat backend processes as stateless and keep configuration, credentials, database connections, and service URLs externalized through environment or deployment configuration. Do not add AWS secrets to source control.
- A future service must own its data and expose a deliberate API or event contract; do not let the frontend or another service access its database directly. Prefer independently deployable containers over coupling services to the Compose network.
- Authentication remains stateless for access tokens. The access token is held in frontend memory only; the HTTP-only refresh cookie reconstructs the session after reload. With “Remember me,” that cookie persists for up to 30 days and can restore the session after a browser restart; otherwise it is a session cookie. Never move the refresh token or access token to `localStorage` as a shortcut.

## Development

- Copy `.env.example` to `.env`, fill the required database values, and generate `JWT_SECRET` with `openssl rand -base64 32`. From the repository root, `docker compose --profile development up --build` starts PostgreSQL, the backend, and the Vite frontend. Use `http://localhost:3000`, `http://localhost:8080`, and PostgreSQL on `5432`. The production-like local profile is `docker compose --profile production up --build`; it serves the frontend through unprivileged Nginx on port `3000` and keeps the backend internal.
- Compose gives the backend the database hostname `db`; a backend started directly on the host uses the `localhost` datasource default and must provide database credentials through environment variables.
- Frontend API endpoints come from `Frontend/.env` (copy `Frontend/.env.example`; `VITE_API_URL=/api` and `VITE_AUTH_URL=/auth`). Vite proxies both paths to the backend so frontend and authentication cookies remain same-origin during local development. Set `VITE_GOOGLE_CLIENT_ID` to enable Google Sign-In. The proxy target defaults to `http://127.0.0.1:8080` for host development; Compose sets `VITE_PROXY_TARGET=http://backend:8080` for the frontend container.
- Backend commands run from `Backend/`: `./mvnw spring-boot:run`, `./mvnw test`, or one test with `./mvnw -Dtest=PortfolioApplicationTests test`.
- Frontend commands run from `Frontend/`: `npm ci`, `npm run dev`, `npm run lint`, `npm run build`, and `npm run preview`.
- Full backend verification should run from the repository root with `docker compose --profile development exec -T backend mvn test`; the current suite covers `AuthService`, `JwtService`, `GoogleAuthService`, `MessageCatalog`, `TradeService`, `AccountService`, `AccountProviderBackfill`, trade import adapters/reader/values/service, price alerts (Bitget client, service, poller), `ApiExceptionHandler`, and Spring context startup. It contained 75 passing tests at the last recorded run (2026-11-26).
- Run PostgreSQL before backend tests or the backend test context may fail while creating the JPA datasource; `docker compose up -d db` is the focused prerequisite.
- The development backend runs as UID/GID 1000 to match the host user and avoid root-owned files under `Backend/target/`. If an older container left root-owned output, correct its ownership before retrying host Maven.

## Boundaries

- Authentication is under `/auth` and uses HTTP-only refresh-token cookies; frontend Axios clients are in `Frontend/src/api` and use `withCredentials`.
- Login, register, refresh, and logout return stable `code`, localized `message`, and `type` (`ERROR` or `SUCCESS`) where a response body is available. Use `MessageCatalog.Codes.*` instead of adding code string literals in controllers/services. Add both Spanish and English entries when introducing a message.
- Registration normalizes email, enforces unique non-null email/username at both service and database levels, and requires passwords with at least eight characters, uppercase, lowercase, and a number. Passwords must not be made globally unique.
- Refresh tokens are rotated on `/auth/refresh`, revoked on logout, and may all be revoked through `/auth/revoke`. The cookie is scoped to `/auth`; preserve `withCredentials` and same-origin proxying when changing API configuration.
- Non-authenticated backend routes require JWT authentication in `SecurityConfig`; update CORS there when adding a new frontend origin.
- Journal visual conventions use a charcoal canvas, flat bordered surfaces, cyan for primary actions, green/red only for financial outcomes, and monospace typography for prices/P&L. Avoid adding generic gradients or decorative cards to journal screens.
- Journal tables must remain horizontally usable on small screens, include an accessible `caption`, and expose status through text as well as color. Dialogs should use `role="dialog"`, `aria-modal`, an accessible label, an overlay, an explicit close button, and Escape-to-close behavior.
- `NewTradeDialog` submits asset, direction, opening price, stop loss, take profit, and quantity to `POST /api/trades` using the selected account. The asset field accepts future `assetOptions` and `onAssetSearch` integration; do not add fake API data as a substitute for the eventual market-data service.
- Accounts own an explicit broker/exchange `AccountProvider` (`SIMPLEFX` or `BITGET`); `broker` is only a display label. New accounts require a provider, and every new trade or file import requires an account with one. Legacy accounts without a provider must be assigned one without changing their ID or existing trades.
- Trade imports are all-or-nothing per file, require the account currency to match the provider P&L currency (`USD` for SimpleFX, `USDT` for Bitget), and never convert currencies. Re-uploading a byte-identical file to the same account is skipped through the `trade_import_batch` SHA-256 hash. Add new providers through a `TradeImportAdapter` component and update the glossary and docs.
- API errors from journal services use `ApiExceptionHandler`, which returns `{"message": "..."}` with the original HTTP status; the frontend reads that message through `apiErrorMessage`.
- Do not edit `Backend/target/` or `Frontend/dist/`; they are generated build artifacts.

## Documentation

- `README.md` is the entry point and documentation index; add new documents there.
- `docs/backend-authentication-and-testing.md` documents the authentication flows, endpoint status codes, message catalog, test inventory, and production considerations. `docs/refresh-tokens.md` covers the refresh cookie and rotation, and `docs/auth-guards.md` covers frontend session handling and route guards. Keep all three aligned with changes to auth behavior.
- `docs/accounts.md` documents accounts and providers, `docs/trades.md` documents trade lifecycle and API behavior, and `docs/trade-import.md` documents supported broker exports, import rules, duplicate-file handling, and limitations. Keep them aligned with provider, account, or import changes.
- `docs/price-alerts.md` documents price alerts, the Bitget price source, and the SSE stream.
- `docs/docker-development-production.md` documents Compose profiles and environment variables; `docs/TEST_BACKEND.md` and `docs/TEST_FRONTEND.md` are the testing guides; `docs/deployment-plan.md` is the pending hosted-deployment plan.
- `GLOSSARY.md` defines provider, legacy account, import currency, and import batch terminology; update it when changing those domain rules.
- When updating test counts or endpoint status codes in docs, verify them against the code or a fresh test run instead of copying older numbers.

## Known Follow-ups

- Rotate any database or JWT credentials that were previously committed; configuration now reads them only from the environment.
- Add the production frontend origin to CORS in `SecurityConfig` (it currently allows only `localhost`/`127.0.0.1` on ports 3000 and 5173).
- Remove the duplicate `spring-boot-devtools` dependency declaration in `Backend/pom.xml`.
- Add integration tests for `AuthController`, cookie behavior, JWT filtering, PostgreSQL constraints, and concurrent registration.
- Add controller-level tests for `TradeImportController` (multipart upload, 10 MB limit, unauthorized access) and service tests for the duplicate-file path (`skipped=true` and the concurrent `409`).
- Imports only skip byte-identical files; overlapping exports still duplicate trades because broker trade IDs are not stored.
- Connect `NewTradeDialog` asset search to a market-data service. Price alerts only get automatic prices for Bitget USDT perpetuals; forex pairs need a keyed provider.
- Move SSE fan-out and the Bitget poller out of per-instance memory before running more than one backend instance.
