# Davidia

Davidia is a full-stack framework for multi-tenant applications, built as a modular monolith with a plugin architecture. The admin console, web apps for WeChat Official Accounts, and WeChat Mini Programs share an identity model, a permission system, and API contracts. Developers can build different distributions from one codebase and enable different features for each tenant within a single deployment.

## Plugin selection and deployment

Each plugin defines its own API and permissions, maintains its database migrations, and provides the corresponding pages and routes for the admin console. Shared functionality lives in `platform-core`. The application entry point, `platform-server`, brings the selected plugins together.

| Stage | Backend | Admin console |
| --- | --- | --- |
| Build-time plugin selection | Maven profiles determine which plugins and Flyway migrations go into the deployment package. | Angular replaces the plugin registry at build time and bundles only the pages and routes for the selected plugins. |
| Per-tenant feature activation at runtime | The server checks API requests against the features enabled for the current tenant. | Menus update when the user switches tenants, and route guards control which pages can load. |

## Identity and access control

- **Global accounts and tenant membership.** A user can belong to multiple tenants, with separate roles and group memberships in each. Each WeChat app maps to a tenant through its AppID. Sign-ins across apps can be linked to one account using a WeChat identifier or a phone number the user has authorized WeChat to share.
- **Cross-client sessions.** Web apps and Mini Programs use bearer tokens to access server-side sessions. The server updates or revokes the session when a user switches tenants, their permissions change, or their access is revoked.
- **Permissions and data scope.** Roles determine which actions a member can perform. Members can receive roles directly or inherit them through groups. Data scopes limit which records a member can read or write at four levels: their own records, their group's records, records belonging to their group or its subgroups, and all records in the tenant.

## How modules work together

Each plugin maintains its own database tables and Flyway migration history. The core module publishes domain events, and plugins subscribe to the events they need. For example, when two accounts merge, each plugin can update record ownership within the same transaction. Clients can then receive a WebSocket notification after the transaction commits.

## Technology stack

| Layer | Technologies |
| --- | --- |
| Backend | Java, Spring Boot, Spring Security, Spring Session, Maven |
| Data and session storage | MySQL, Flyway, Redis |
| Admin console and WeChat Official Account web apps | Angular, Angular Material, TypeScript |
| WeChat Mini Programs | Native Mini Programs, TypeScript, Tailwind CSS |
| Repository and build tooling | Monorepo, Maven subprojects, pnpm workspace |

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — Module boundaries, account and tenant models, permissions, API contracts, and plugin integration across the backend and frontend.
- [Server configuration guide](docs/SERVER.md) — Ubuntu environment setup, databases, HTTPS, Nginx, and systemd service configuration.
