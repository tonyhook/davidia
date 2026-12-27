# Davidia

[简体中文](README.zh.md)

Davidia is a full-stack framework for multi-tenant applications. It uses a plugin architecture within a modular monolith.

Small applications often need the same accounts, permissions, admin console and mobile entry points. Running a separate service for each application adds overhead. Keeping them in one project can tie their releases together. Davidia lets teams maintain each business independently and choose which ones share a JVM.

## Plugin selection and deployment

A business plugin keeps APIs, permissions, admin pages and routes together. Developers can build an executable JAR with an embedded admin console from their own repository using Davidia sources directly. An application can also select several plugins for a shared deployment.

For example, a school running program and an advertising service can share a deployment. Each has its own plugin, business domain, entry point and accounts. Several schools can use the same running program as separate tenants.

## Identity and access control

Davidia aims to give web clients, WeChat Official Account web apps and WeChat Mini Programs a common session mechanism and API contracts. Plugins can manage consumer identities independently or bind verified credentials to existing accounts.

- **Business domains and tenant membership.** Each business domain has its own entry point and account namespace. A domain-owned account can accept invitations from several tenants in its namespace, with separate roles and group memberships in each.
- **Cross-client sessions.** Web clients, WeChat Official Account web apps and Mini Programs use bearer tokens to access server-side sessions. The server updates or revokes the session when a user switches tenants, their permissions change, or their access is revoked.
- **Permissions and data scope.** Roles determine which actions a member can perform. Members can receive roles directly or inherit them through groups. The business plugin determines which records a member can read or write.

## Module interactions

Each plugin maintains its own database tables and Flyway migration history. The core module publishes domain events, and plugins subscribe to the events they need. Clients can then receive a WebSocket notification after the transaction commits.

## Technology choices

| Layer | Technologies |
| --- | --- |
| Backend | Java, Spring Boot, Spring Security, Spring Session, Maven |
| Data and session storage | MySQL, Flyway, Redis |
| Admin console and WeChat Official Account web apps | Angular, Angular Material, TypeScript |
| WeChat Mini Programs | Native Mini Programs, TypeScript, Tailwind CSS |
| Repository and build tooling | Maven multi-module builds, pnpm workspaces |

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — Platform libraries, applications, plugins and tenants.
- [Account and identity model](docs/IDENTITY.md) — Account ownership, sign-in identities and the account lifecycle.
- [Tenants and authorization](docs/AUTHORIZATION.md) — Administration, invitations, packages, roles and workspaces.
- [Contributing](CONTRIBUTING.md) — Coding conventions, isolation checks and commit guidelines.
- [Server setup](docs/SERVER.md) — Ubuntu, databases, TLS, Nginx and systemd.
- [Local development](docs/DEVELOPMENT.md) — Source layout, setup, debugging and tests.
- [Example](example/README.md) — Run and package the reference application.
- [Plugin development](docs/PLUGIN-DEVELOPMENT.md) — Build an independent application using the records plugin.
