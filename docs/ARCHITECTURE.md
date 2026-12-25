# Davidia architecture: a multi-tenant plugin platform for web and WeChat

> **Scope:** The desktop admin console, web apps for WeChat Official Accounts, WeChat Mini Programs, and their shared backend core.

## 1. Design goals

Davidia brings REST APIs, WeChat integration, tenant management, and access control into a common application framework.

- **Selective deployment.** Independent business modules share account management logic, tenant management, WeChat authentication, and frontend infrastructure. Build-time selection determines which APIs, database migrations, and admin pages ship. Runtime controls determine which installed features each tenant can use.
- **Typed contracts.** Explicit types across the backend and frontend make API behavior visible and reduce unnecessary layers of indirection, including when working with AI coding tools.
- **External configuration.** Following the Twelve-Factor configuration principle, deployment-specific settings stay outside Git. An external file alongside the executable JAR overrides packaged defaults.
- **Accessibility and responsive interaction.** The web clients use Angular 22 Signals and Material 22 to show optimistic updates immediately. The Mini Programs use native components, TypeScript, and Tailwind CSS for a lightweight, consistent interface.

## 2. Technology stack and monorepo

The backend and frontend share a repository so both sides of an API change can land in one commit. The project does not use Git submodules (`git submodule`).

### 2.1 Technology choices

- **Build and package management.** Apache Maven 4.0 builds the backend. The Maven Wrapper in `.mvn/wrapper/` pins the build tool version. The frontend uses a pnpm workspace.
- **Backend.** Java 25 with virtual threads enabled, Spring Boot 4.2, Spring Session with header-based session IDs, Spring Security, and independent Flyway migration histories.
- **Admin console and Official Account web apps.** Angular 22 runs in zoneless mode with Signals, `httpResource`, and `linkedSignal`. Angular Material 22 provides Material 3 semantic CSS variables and light and dark themes.
- **WeChat Mini Programs.** Native Mini Programs use strict TypeScript, Tailwind CSS through `weapp-tailwindcss`, and a small set of shared UI components.

### 2.2 Repository layout

```text
davidia/
├── .github/workflows/             # Separate CI/CD pipelines filtered by backend/** and frontend/**
├── .gitignore                     # Build outputs, dependency directories, and deployment-specific application*.yml
├── docs/                          # Architecture and domain design documents
├── backend/                       # Modular monolith built with Maven 4 subprojects
│   ├── .mvn/wrapper/              # Pinned Maven version
│   ├── pom.xml                    # Parent POM, Spring Boot 4.2 BOM, and shared revision
│   ├── platform-core/             # Tenant context, sessions, WeChat identities, domain events, WebSocket delivery
│   ├── biz-alpha/                 # Plugin A entities, Flyway scripts, API, and optional defaults
│   ├── biz-beta/                  # Plugin B entities, Flyway scripts, API, and optional defaults
│   └── platform-server/           # Application entry point; Maven profiles select plugin JARs
└── frontend/                      # pnpm workspace
    ├── pnpm-workspace.yaml
    ├── apps/
    │   ├── admin-web/             # Angular 22 and Material 22 for the console and Official Account web apps
    │   ├── miniapp-alpha/         # Native Mini Program for A, with TypeScript and Tailwind
    │   └── miniapp-beta/          # Native Mini Program for B, with TypeScript and Tailwind
    └── packages/
        ├── shared-types/          # Shared DTO interfaces, enums, and error codes
        ├── biz-alpha/             # Angular admin plugin for A
        └── biz-beta/              # Angular admin plugin for B
```

### 2.3 Branches and commits

- **Trunk-based development.** Keep the protected `main` branch buildable and deployable. Use short-lived `feat/*` and `fix/*` branches and delete them after merge.
- **Conventional Commits.** Use the scope to identify the affected area. Examples include `feat(backend):`, `feat(shared):`, `feat(admin):`, `fix(miniapp):`, and `chore(repo):`.

### 2.4 Plugin identity and namespaces

A plugin delivers a capability. A business domain groups capabilities behind an entry point. A tenant is the unit of contracting, billing and data isolation. These identities are independent. A domain can combine plugins, and several domains can reuse one plugin. Changing a hostname or switching tenants leaves plugin identity intact. Never infer a slug from a hostname, derive a domain from a slug or grant tenant data access based on plugin ownership.

#### Self-description, discovery and admission

1. **Declare.** Each plugin supplies its own `descriptor` (stable `slug`, display `name` and `version`) and `resources` for registration. Each business plugin ships a backend module and a frontend package with the same slug. Each side chooses which resources to supply.
2. **Discover.** Maven profiles select the deployment scope. The build passes the selected business modules to pnpm. At startup Spring discovers `BusinessPlugin` beans and the Angular host reads the selected packages’ default exports. Hosts need no central list of plugin identities or entry class names.
3. **Validate.** Use 1–32 lowercase ASCII letters, digits and hyphens. Start with a letter and use single hyphens only between nonempty segments. The platform reserves `core`, `platform`, `iam`, `tenant` and `flyway`. Each host independently checks descriptors, slug uniqueness among its selected plugins and supported resources. Conflicts fail startup to prevent silent replacement.

These checks cover only plugins assembled in each host. Reserving absent plugins’ names, managing ownership across deployments and verifying publishers belong to the distribution system. Self-description alone cannot establish publisher identity.

| Purpose | Naming convention for `example` |
| --- | --- |
| Slug and Maven profile | `example` |
| Maven artifact and frontend workspace package | `biz-example`, `@davidia/biz-example` |
| Admin route and permission | `/biz/example/records`, `example:record:read` |
| API, translation and cache keys (convention) | `/api/plugins/example/tenants/{tenantId}/records`, `plugins.example.records.heading`, `example:…` |
| Data table and migration history (convention) | `example_record`, `flyway_history_example` |

Replace hyphens with underscores in migration directory names and SQL identifiers. Slugs exclude underscores. For example, `test-charts` uses `db/migration/test_charts` and `flyway_history_test_charts`.

## 3. Backend architecture (Spring Boot 4.2 and Maven 4)

### 3.1 Building Maven 4 subprojects

- **Subproject declarations.** The parent `pom.xml` declares subprojects with `<subprojects>`, the successor to `<modules>`. This terminology distinguishes Maven projects from Java Platform Module System modules. The build can also discover subprojects automatically.
- **Parent inference.** Subprojects can infer parent coordinates, avoiding repetition of `groupId`, `artifactId`, and `version` in each `<parent>` declaration.
- **Shared revision.** Maven separates the build POM from the consumer POM. The project uses `${revision}` for a common version across subprojects without a separate `flatten-maven-plugin` step.
- **Parallel builds.** Maven 4's tree-based lifecycle schedules work across subprojects to reduce packaging time.
- **Migration.** For a project starting with Maven 3.9.x-compatible syntax (`modelVersion 4.0.0`), the migration path calls for upgrading to Maven 4.0 and running `mvnup` to adopt `modelVersion 4.1.0`.

### 3.2 Backend plugin assembly (`platform-server`)

#### Module responsibilities

With no business plugins installed, the platform must still start, migrate core data, initialize the administrator, sign in, return the current profile and sign out. To decide who owns a behavior, ask which module remains responsible when all business plugins are removed.

| Module | Responsibility | Examples |
| --- | --- | --- |
| `platform-core` (required) | Own core features, their controllers, configuration and extension contracts. Remain independent of individual business plugins. | `ApiSecurity`, `CurrentUserController`, `CoreMigrationConfiguration`, `BusinessPlugin` |
| `platform-server` | Start the application and select modules and replaceable infrastructure implementations. | `DavidiaApplication`, MySQL driver, Flyway MySQL adapter, Redis session store |
| `biz-*` (optional) | Implement business features and declare requirements through core contracts. | `ExamplePlugin` declares the example plugin’s permission keys. |

For example, the core defines how to read session IDs from request headers. Deployments choose a session store. Changing that store should preserve authentication rules.

Maven profiles and Spring startup scanning assemble plugins. Changing the selection requires rebuilding and redeploying. Installing plugins after deployment requires runtime registration, removal and permission updates. Core features must remain available throughout the plugin lifecycle.

#### Build-time selection

By default, `platform-server/pom.xml` includes `platform-core` and the platform’s runtime dependencies. Each optional business module declares its dependency in a separate Maven profile. Run these commands from `backend/`.

| Build target | Command |
| --- | --- |
| Platform only | `./mvnw -pl platform-server -am package` |
| Platform and example plugin | `./mvnw -pl platform-server -am -Pexample package` |

Activating the `example` profile adds `biz-example` to the server dependencies. Separate multiple defined profile names with commas.

#### Component discovery at startup

`DavidiaApplication` scans Spring components under `com.addavidia.platform`. Each backend plugin provides a `BusinessPlugin` entry bean. Its `descriptor()` returns a `PluginDescriptor` and `resources()` defaults to an empty list. Spring injects the discovered entries into the core’s `PluginRegistry`. The core checks each concrete `PluginResource` type and publishes immutable results after validation. With no business plugins, both sets are empty.

The host prefixes plugin routes with `/api/plugins/{slug}/tenants/{tenantId}`. Place each `@TenantRestController` in the package of its `BusinessPlugin` entry class or a subpackage. Declare only local paths such as `/records`. Entry packages must sit under `com.addavidia.platform`, outside `core`. Plugins cannot share or nest entry packages.

Each handler must declare exactly one of `@MemberOnly` or `@RequirePermission("example:record:read")`. The host rejects ordinary plugin controllers, missing or conflicting declarations and permission keys unregistered by the owning plugin at startup. Every request requires an active workspace, current membership and an enabled plugin. `@MemberOnly` requires no package or role. `@RequirePermission` also checks the member’s effective permission. These checks run even if the handler omits the optional `TenantScope` parameter.

`@davidia/plugin-api/api` exports the framework-independent TypeScript factory `createPluginApi({ slug, baseUrl, tenantId })`. Angular provides the instance through the route-level `pluginApi` token. Other clients can call the factory directly with an optional absolute service URL in `baseUrl`. For example, `api.tenant('/records')` builds the path `/api/plugins/{slug}/tenants/{tenantId}/records`. Each instance captures its tenant at creation. Create a new instance on tenant switches. Calling `tenant()` without a tenant throws. Clients handle query parameters, authentication and network requests.

To add a platform resource, define a new `PluginResource` type and its handler in the core. Controllers, services and event listeners continue to use Spring’s native registration mechanisms.

Plugins can also supply non-sensitive defaults through an import such as `spring.config.import=optional:classpath:application-example.defaults.yml`. The application can start without the file. The permission catalog lives in memory. Packages and roles store fully qualified keys (`slug:resource:action`, at most 255 ASCII characters including the slug and separators).

### 3.3 External configuration and secrets (`application.yml`)

Deployment settings are managed outside the repository. This keeps secrets out of source control and allows each environment to supply its own configuration without a separate configuration service.

1. **Git exclusions.** The root `.gitignore` excludes deployment-specific `application*.yml` and `application*.properties` files. Only the sanitized `application.example.yml` template is committed.
2. **Deployment overrides.** Put the production `application.yml`, including database credentials, Redis secrets, and the WeChat `AppSecret`, alongside `davidia.jar` or in its `./config/` subdirectory. The application loads these external settings over its packaged defaults.

   ```text
   /opt/deploy/alpha-app/
   ├── davidia.jar                # Executable application
   └── application.yml            # Deployment settings maintained by operations
   ```

3. **Startup checks.** During bootstrap, check that the external configuration supplies the required data source settings. If any are missing, display a message in Chinese explaining how to create the file from `application.example.yml`.

### 3.4 REST API contracts

| Operation | Contract |
| --- | --- |
| Read (`GET`) | Retrieve a paginated list or look up a resource by ID. Map query parameters to an immutable Java `record` that corresponds to the frontend's `httpResource` request. |
| Create (`POST`) | Return `201 Created` and the new resource DTO. |
| Replace (`PUT`) | Submit the complete resource from a full edit form to replace its current representation. |
| Update (`PATCH`) | Give frequent operations such as toggling a status, renaming an item inline, or transferring ownership a descriptive subpath and a small request record. For example, pair `@PatchMapping("/{id}/status")` with `record UpdateStatusRequest(@NotNull Boolean active) {}`. |
| Delete (`DELETE`) | Return `204 No Content`. |

Enable `spring.mvc.problemdetails.enabled=true` globally. Business validation and authorization errors use the RFC 9457 `ProblemDetail` JSON format.

Full edits of business domains (including the primary host), tenants, plugin bindings, packages, tenant roles, applications and clients must include the original `version`. A `null` plugin binding version allows initial creation only. In one transaction, check ownership and version, increment the parent version and save any associated sets. A stale edit returns `409 Conflict` with `code=staleVersion`. Prompt the user to refresh without retrying automatically. Read-only reports and independent secret replacements do not use edit versions. Session revocation uses a separate `session_version`.

### 3.5 Admin entry points and sessions (Spring Session)

Enabled console accounts sign in through their own hostnames without requiring roles or memberships. Consumer status alone grants no console access.

The global console and each business console use distinct hostnames. The server resolves the entry point from configured hostnames and checks that the session belongs to that business domain. Global administration requires the global administrator role. The business console checks domain administration and tenant membership separately. Several hostnames can share a deployment.

For each protected API request, the entry check loads current platform roles and verifies access in one query. Spring Security uses these roles in a request-local security context. Grants and revocations take effect on the next request without rewriting the session. A user who loses business administration retains workspace access through active tenant membership.

#### Administrative responsibilities

- `GLOBAL_ADMIN` handles platform IT, including creating, configuring and disabling business domains. Domain creation provisions the first `BIZ_ADMIN` in the same transaction. It grants no tenant management rights.
- `BIZ_ADMIN` creates, lists, edits, enables and disables tenants in its own domain. This grant is independent of `tenant_member`, so an operator can create the first tenant. The server scopes tenant queries and updates to the domain in the session.
- Neither role grants access to tenant business records. Tenant workspaces require active membership, with actions and records governed by tenant permissions and data scope.

- **Session context.** Spring Session stores sign-in state on the server. Clients hold an opaque session identifier. A domain operator session identifies the account and business domain. Entering a workspace associates the active tenant and membership with the session. The server checks current grants on every protected request so revocation takes effect on the next request.
- **Session updates.** Sessions carry the account’s `iam_user.session_version` at sign-in. Changing or resetting a password and disabling or enabling the account increment this value and permanently invalidate older sessions. Disabling a business domain or tenant suspends access. Each request checks the current hostname binding. A valid token works on a new or restored hostname for the same namespace. Membership and permission changes apply on the next request.

### 3.6 Tenants, memberships and WeChat sign-in

#### Tenant boundaries

An ordinary account (`iam_user`) can hold separate memberships (`tenant_member`) in several tenants within one business domain. Each tenant contracts, subscribes and settles its bills independently and manages its own members, permissions and business data.

For example, companies A, B and D use the same business console. An administrator of A and B can see and switch between only those two tenants. The server must reject a request specifying D’s tenant ID directly. The administrator’s partners in A gain no access to B through their shared administrator.

Common shareholders or administrators create no hierarchy between tenants. The model has no group or parent tenants. Consolidated reports can aggregate data across a separately authorized set of tenants.

#### Selecting and switching the active tenant

`GET /api/me/tenants` lists the account’s eligible tenants in the current domain as `id` and `name`, ordered by ID. `BIZ_ADMIN` alone adds no tenants. The result can be empty. `GET /api/tenants` remains restricted to business administrators.

The workspace uses the following rules to select and switch tenants.

1. On entry to a tenant workspace, the server lists only tenants in the current business domain where the user has an active membership. Deny access to the tenant workspace if none qualify.
2. Remember the last active tenant per user and business domain. Restore it automatically if still accessible. Enter the sole eligible tenant automatically. If the previous selection is missing or invalid, select and remember the eligible tenant with the lowest ID.
3. Before switching, the server rechecks the target tenant’s domain and the user’s membership. On success, recompute roles, permissions and data scope for that membership and load the target tenant’s package grants. Administrators with limited scope can manage only their assigned resources (§3.7).

#### Core data model

| Layer | Table | Purpose |
| --- | --- | --- |
| Account | `iam_user` | Ordinary accounts belong to one business domain. Global administrators are separate. If stored, a contact phone number is optional and non-unique. |
| Platform | `platform_role_grant` | Assign platform roles such as `GLOBAL_ADMIN` and `BIZ_ADMIN` to accounts. |
| Business domain | `biz_plugin` | Enabled plugins and display order within a domain. |
| Business domain | `biz_package`, `biz_package_permission` | Packages of fully qualified permission keys. A package can combine permissions across plugins. |
| Tenant | `tenant_info` | Each tenant belongs to one business namespace through `namespace_id`, which determines its domain. |
| Tenant | `tenant_app` | Independently operated product with a unique name within its tenant. |
| Application | `app_client` | Access channel. Names are unique per application and client type. Several clients may share a type. |
| Client | `wechat_client` | Shares its client’s primary key. The WeChat AppID is globally unique. Only ciphertext is stored for AppSecret. |
| Tenant | `tenant_package_grant` | Zero or more grants of packages in the tenant’s domain. |
| Tenant | `tenant_member` | An account’s membership in a particular tenant, assigned through the admin console. |
| Tenant | `tenant_platform_role_grant` | Assign platform-defined tenant roles to members by role code. |
| Tenant | `tenant_role`, `tenant_role_permission`, `tenant_role_grant` | Tenant-defined business roles, their permissions and assignments to members by role ID. Role names are unique within a tenant. |
| Tenant | `tenant_group`, `tenant_group_member`, `tenant_group_role` | Hierarchical groups or departments, group memberships, and roles inherited through groups. |

#### Application management and access

The active workspace’s `TENANT_ADMIN` manages products and clients in Applications. Each operation checks active membership, role and ownership throughout the hierarchy, independently of packages and plugins. Every client belongs to an application. Console operations use `/api/tenants/{tenantId}/apps`, with `clients` for listing and editing and `wechat-clients` for registration and secret replacement under each application.

Administrators declare and can correct the client type (Mini Program, subscription or service account). Direct registration verifies credentials with WeChat stable_token in normal mode outside the write transaction, then creates both records atomically. Ownership and AppID are fixed. Secrets are write-only. Failed replacements preserve the previous value. Disabling retains names and credentials. Deletion and migration are outside this contract.

Disabling a domain or tenant suspends access. Unexpired application sessions resume when restored. The session version of a console account affects only console sessions. Disabling an application or client increments its own session version, permanently revoking sessions in that scope. Renaming, correcting the type and replacing credentials preserve sessions.

#### Control and data planes

**The plugin owns the Mini Program source. The application owns each deployed client.** A business domain enables plugins. A tenant manages applications. One plugin can ship the same source under multiple AppIDs with distinct branding, layouts and content. Plugins can offer explicit bulk operations across clients.

Davidia runs the control plane and can host business APIs. Plugins may deploy any subset of their data plane independently. An anonymous ad service can route by AppID alone without internal IDs, a gateway, heartbeats or startup registration. Operations using hosted sessions or WeChat require those services to be available. The native TypeScript SDK sends requests only on demand. Construction performs no network calls or implicit sign-in.

#### Hosted Mini Program requests

The host mounts each plugin’s `@AppRestController` at `/api/apps/plugins/{slug}`. The WeChat adapter reads the AppID from Referer as a routing hint. The host checks client type and availability of the client, application, tenant, domain and domain plugin. Plugins scope reads and writes to the supplied `AppScope(bizId, tenantId, appId)`. Caller-supplied tenant IDs and OpenIDs have no authority.

WeChat is the first shared external service. Each client has a reusable thread-safe `WechatService` that reads current credentials on use. Plugins submit a temporary wx.login code for server-side exchange for an OpenID and optional UnionID. Plugins decide whether to sign in. Secrets and WeChat session keys stay on the server. See [identity](IDENTITY.md) for session boundaries.

### 3.7 Authorization and row-level access (RBAC, groups, and DataScope)

**Plugins declare permissions. The core assigns namespaces.** Each permission declares a relative key and names in English and Simplified Chinese. The example plugin includes `new PermissionResource("record:read", "Read records", "查看记录")` in `resources()`. The core prefixes the relative key with the validated slug to form `example:record:read`. Different plugins can reuse a relative key. Repeated local keys, fully qualified keys and role names fail startup.

**Registration and grants are separate.** The permission catalog lives in memory. Account-level platform roles include `GLOBAL_ADMIN` and `BIZ_ADMIN`. Registering a permission neither grants it to either role nor protects an endpoint automatically. Plugins reference their own permissions and interact through explicit contracts. Module boundaries in a shared JVM rely on trusted code and review and cannot isolate malicious plugins.

Plugins declare the permission required for each operation. Core checks membership, packages and roles. Plugins must not replace the global authentication filter chain or change access rules for other modules.

#### Entry and administrative authority

Each Biz has one primary namespace and may have additional namespaces. Each namespace has one entry. The primary namespace is created with the domain, cannot be deleted independently and can also host ordinary tenants. Core manages the primary entry’s host and artwork.

Only the primary entry admits `BIZ_ADMIN` for domain administration. `GET /api/entries` lists all entries in the domain, including those without tenants. Tenant creation selects a sole entry automatically. With multiple entries, the administrator must specify a `namespaceId` in this domain. Editing a tenant preserves its namespace. Membership requires the account and tenant to share a namespace. Package grants can span namespaces within the same Biz.

Core manages its accounts through `/api/accounts`. Biz uses `/api/entries/{namespaceId}/accounts` and explicitly selects a namespace in its domain, including the primary one. Tenants manage members through `/api/tenants/{tenantId}/members`. Entry administration uses `@PreAuthorize` for platform roles. Tenant administration uses `@RequireTenantRole` to check the target tenant against the active workspace and the current member’s roles before invoking the handler. Authorization applies at request admission. Revocation takes effect on the next request. Writes still enforce business constraints under lock, including retaining the last active administrator and consuming invitations only once.

Core enables plugins and sets their display order per domain. Package and role editors display names by plugin and store qualified keys. Show retained keys from uninstalled plugins so that administrators can remove them.

One transaction creates the tenant, creates an account or selects an enabled Biz-owned account in that namespace, creates the first membership and grants `TENANT_ADMIN` through `tenant_platform_role_grant`. A duplicate username in the selected namespace rolls back the entire operation. Provisioning grants no package or business role. This role manages members, roles and grants and can inspect entitlements within its own tenant, even without a package. Administrators may explicitly assign themselves business roles. Parent administrators do not become members automatically.

#### Tenant business operations

For an active domain, tenant and membership, require all three conditions for the same fully qualified permission key.

1. The deployment registers the key and its plugin is enabled in this domain.
2. At least one package granted to this tenant includes the key.
3. At least one of the member’s roles in this tenant includes the key. Roles inherited through groups also apply only within their tenant.

`BIZ_ADMIN` defines packages and grants them to tenants in the same domain. A tenant can hold multiple packages. New tenants have no business permissions. Even default packages require explicit grants. `TENANT_ADMIN` defines business roles and assigns them to members of the same tenant. Members can hold zero or more platform-defined tenant roles and zero or more business roles. Membership itself requires no role.

On each request, intersect the union of package permissions with the union of the member’s business role permissions. Package edits apply immediately. Platform roles play no part in this calculation. Administrators may add only permissions currently available to the tenant. When a package or plugin becomes unavailable, existing assignments remain visible and removable. They take effect again when access returns. Disabling a member preserves role grants. Revoking a grant preserves the account.

#### Data scope

Authorization only grants or denies access. On success, the host binds the verified `bizId` and `tenantId` to the request as a `TenantScope`. Scope every tenant read and write to both domain and tenant, including access by record ID. Shared domain resources stay within their domain. Consumer services require an active tenant, including services operated directly by the platform.

For narrower row-level access, combine role scope (`ALL`, `GROUP_AND_SUB`, `GROUP_ONLY`, `SELF_ONLY`) with the record’s `owner_id` and `owner_group_id`. Use `DataScopeGuard` before writes and authorize `PATCH /{id}/owner` separately for ownership transfers.

### 3.8 In-process events and real-time notifications

The core module, `platform-core`, must remain independent of every `biz-*` module. It publishes cross-module events through `ApplicationEventPublisher`.

- **Transactional changes.** A synchronous `@EventListener` applies changes within the original transaction. If a change fails, the entire transaction rolls back.
- **After-commit work.** External notifications and logging use `@Async` with `@TransactionalEventListener(phase = AFTER_COMMIT)` to run on virtual threads after a successful commit.
- **Client delivery.** All clients use native WebSocket connections. A `TextWebSocketHandler` maintains connections indexed by `(tenantId, userId)` and sends JSON messages when business events occur. The admin console can display a `MatSnackBar`, and a Mini Program can call `wx.showToast`.

### 3.9 Backend layers and data models

**Separate behavior by responsibility. Share data models when their meaning and exposure match.** Organize code by business area. Place shared capabilities such as authentication and users in `platform-core`, plugin-specific behavior in `biz-*`, and startup and selection of modules and infrastructure adapters in `platform-server`. Small features can keep related classes in one package with package-private visibility. Expose explicit contracts across modules.

#### Call direction and transactions

Ordinary HTTP requests follow `Controller → Service → Repository`. The current-user endpoint illustrates the responsibilities of each layer.

| Role | Responsibility | Example |
| --- | --- | --- |
| Controller | Read the request and authenticated identity and return the response | `CurrentUserController` reads the account principal and request host. |
| Service | Apply business rules, coordinate operations and define transaction boundaries | `EntryAccess` checks the account against the requested entry before returning its profile. |
| Repository | Execute parameterized SQL with `JdbcClient` and map results | `UserRepository` queries profiles and credentials separately. |

Management services use `list`, `get`, `create` and `update` for standard operations. Keep domain verbs for distinct actions such as registering a WeChat client or replacing its secret. Repositories use `findAll` and `findById`. A single lookup returns an `Optional` so the service can decide how to handle a missing record. Keep request records shared with a business operation alongside the resource. Records used only to unpack HTTP requests stay in the controller.

A startup task can coordinate its own work and call a repository directly. For example, `AdminBootstrap` calls `lockUninitializedAdmin()` and `updatePasswordHash()` in one transaction so that the row lock acquired by `SELECT … FOR UPDATE` covers the update. The repository still owns SQL and result mapping.

Extract a service interface when clients need an independent contract or multiple implementations. Introduce a DAO when lower-level operations have a distinct responsibility, such as complex table access shared by several aggregates.

#### When to share or split models

Prefer immutable Java records for read-only data. Name types by purpose. Use suffixes such as `Request`, `Response` or `Projection` where a type belongs to a specific boundary. Consider what the fields mean, who may see them and why they might change.

- **Share.** `GET /api/me` needs only `userId`, `username`, `bizId`, `entryName` and `platformRoles`. The service and controller can pass through the repository’s `CurrentUserProfile` without copying the same fields at each layer.
- **Split.** Login verification requires a password hash. Query `AdminCredentials` separately and keep it within the authentication flow. If the internal profile later gains sensitive fields or the API evolves independently, map to a dedicated response type at the boundary.

## 4. Independent database migrations with Flyway

Plugins can be packaged in any combination. Three rules keep their schemas independent:

1. **Table namespaces.** Core tables use the `iam_` and `tenant_` prefixes. Each plugin uses its own prefix, including for common entities such as `alpha_record` and `beta_record`. Unqualified generic names are prohibited.
2. **Separate migration histories.** The platform migrates Core first, then every installed plugin in slug order, regardless of the entry hostname. Plugins supply versioned SQL or Java migrations for schema changes and initial data under their own directory, such as `classpath:db/migration/alpha/`. Each plugin has its own history table, such as `flyway_history_alpha`. Removing a plugin preserves data and history. Reinstalling it applies pending versions only.
3. **Logical references.** Business tables reference core records by ID. Database foreign keys and SQL `JOIN` operations across business plugins are prohibited.

## 5. Frontend architecture (Angular 22 and WeChat Mini Programs)

### 5.1 Angular 22 admin console and Official Account web apps

The web clients run without `zone.js` and use Signals to drive updates. Material 22 themes and Material 3 semantic CSS variables support light and dark modes without `::ng-deep`.

The shared `createOptimisticList` helper coordinates reads, edits, and pagination:

- **Reads (`GET`).** Bind `httpResource` to filter and pagination signals. Changing a parameter cancels the previous in-flight request.
- **Inline updates (`PATCH`).** A writable local copy backed by `linkedSignal` updates immediately, with a spinner on the affected row while the request is pending. For toggles, RxJS `groupBy(id) + switchMap` supersedes the previous request for the same record. For deletes and submissions, `exhaustMap` ignores repeated clicks while the operation is pending. On a network or server error, restore the affected row's snapshot and show the reason in a `MatSnackBar`.
- **Pagination after writes.** After a successful create (`POST`), return to the first page and reload. After a successful delete (`DELETE`), if the current page is empty and is not the first page, move back one page and reload.

### 5.2 Native WeChat Mini Programs with TypeScript and Tailwind CSS

- **Shared UI primitives.** The Mini Programs use native components, strict TypeScript, and `weapp-tailwindcss`. A set of five or six reusable, slot-based components keeps the UI lightweight. Examples include `ui-card`, `ui-button`, `ui-empty`, `ui-bottom-sheet`, and `ui-form-field`.
- **On-demand requests.** WeChat supplies the Referer. The SDK sends its bearer credential only to the configured hosted plugin API. Independent services can use native requests directly.

### 5.3 Runtime translation keys

Each key identifies a complete message that can be translated independently. Use English lowerCamelCase segments in the order owner, context, purpose, meaning, as in `auth.login.errors.missingCredentials`. A heading can end at `auth.login.heading`. All locales implement the same keys. Keep keys stable through copy edits, component moves and catalog file splits.

- **Ownership.** Use domain names such as `auth` and `account` for platform features, `shell` for the application shell and `plugins.<slug>` for plugin-owned copy. Use `shared` for messages whose meaning, tone and reasons to change coincide across features.
- **Context and purpose.** A context can be a workflow, view or domain concept such as `login`, `profile` or `roles`. Group field labels under `fields`, commands under `actions` and failures under `errors`. The login input and profile display each own a username label. Views share the session action `auth.session.actions.signOut`.
- **Validation and errors.** Select keys by the condition that triggered the message. Missing login credentials use `auth.login.errors.missingCredentials`. A reusable inline “Required field” message can use `shared.validation.errors.required`. Map server error codes in the context of the operation. Store keys and parameters in UI state and resolve them against the active locale at render time.
- **Maintenance and review.** Supply every locale in the same change. Use named parameters for dynamic values in complete sentences and locale-aware plural forms for counts. Before adding a key, check the same owner and context for an existing message with the same intent. Reuse a key when future wording changes should reach both places together.

### 5.4 TypeScript imports and object formatting

1. Group Angular (including Material and CDK), other external dependencies, workspace packages (`@davidia/*`), application aliases and relative imports in that order. Skip empty groups and separate groups with one blank line.
2. Use case-insensitive natural order by module path within each group. Type-only imports belong to the same source groups.
3. Merge compatible imports from the same module. List named values before named types, sorting each set by local name without regard to case.
4. Mark type-only references explicitly. Use `import type` for a declaration containing only types and `import { Component, type OnInit }` for mixed imports. Keep runtime values such as injection tokens as value imports.
5. Preserve the execution order of side-effect imports such as `import './setup'`. Sort each side independently.
6. In `admin-web`, use `@core/*`, `@shared/*` and `@features/*` for cross-directory imports of core services, shared components and features. Use `./` within a directory.
7. In TypeScript object literals with two or more properties, put each property on its own line and separate the braces from the properties. Single-property objects may stay on one line. This rule excludes destructuring and named imports.
8. In TypeScript and JavaScript, always use braces around the bodies of `if`, `else if`, `else`, `for`, `while` and `do...while`, even for a single statement.

Group management pages by resource under `features/`. Applications and clients each own their list, editor, data definitions, styles and translations. The client page imports the application type. Routes express the navigation hierarchy.

From `frontend/`, run `pnpm format` to fix files or `pnpm format:check` to check them. ESLint identifies type-only references from TypeScript usage and checks object literal line breaks and control flow braces. The Prettier plugin merges, groups, sorts and formats imports. Running Prettier alone in an editor performs only the latter step.

### 5.5 TypeScript project configuration

Keep shared compiler options in `frontend/tsconfig.json`. Register each application or package in its `references` so editors can locate the owning project. Each project uses `extends` to inherit the shared options and declares its own source patterns, path aliases, runtime libraries and framework settings. Keep test files outside the application compilation.

### 5.6 Admin plugin assembly (`admin-web`)

#### Build-time selection

Use pnpm from `frontend/`. The `packageManager` field in `package.json` pins its version. If Corepack is installed but `pnpm` is unavailable, run `corepack enable pnpm` once.

- Run `pnpm install` to install dependencies and `pnpm test` to run the plugin tests.
- `pnpm build` or `pnpm start` selects the platform alone.
- `pnpm build --plugins=biz-example` builds the example. Use `pnpm start --plugins=biz-example` for development.
- Separate registered names with commas. Unknown or empty names fail before Angular starts. Repeated names are included once.

Create a workspace package under `packages/biz-<name>` and register it once as an `@davidia/biz-<name>` workspace dependency of `apps/admin-web`. Keep page code and translations in the plugin. Register the package's TypeScript project as described in §5.5.

The launcher generates static imports in the ignored `apps/admin-web/.generated/` directory. Build and serve use separate manifests. Restart the development server to change its selection. Direct imports from the shell or another plugin would bypass the selection.

#### Resource registration at startup

Each business package exports a `BusinessPlugin` object by default. Its `resources` array lists only the resources it supplies. Each entry’s `type` determines the type of its `value`. A plugin can supply one resource type or combine several without placeholders for unused types.

The launcher generates static imports and package names for the selected plugins. At startup the host checks each declared slug against its package name, for example `example` and `@davidia/biz-example`. The host dispatches each resource by `type` in plugin selection order and then declaration order. The host supports `routes`, `menu` and `translations`. The host prefixes child routes with `biz/<slug>`, applies access guards, and registers the wildcard last. For example, `records` becomes `/biz/example/records`.

To add a resource type, declare its value type in `PluginResourceMap` and add its handler to the host’s `resourceProviders`. Existing plugins and the build script need no changes.

#### Navigation ownership and display order

Developers declare navigation independently of routes. Each item has an ID, a localized label, an icon, a target and optional query parameters. Several items may target one route with different filters. Detail routes need no menu item. The server authorizes data access independently of menu visibility.

Core and each plugin own their entire menu trees. Qualify local IDs with the owner (`core` or the plugin slug). Reject duplicate IDs within one owner and allow identical names across owners. Never append to, merge or override another owner’s tree. Preserve declaration order within each owner. Assembly order cannot change ownership or meaning.

A business domain orders whole plugins. Core stores one `biz_plugin` binding per `(biz_id, plugin_slug)` using the stable descriptor slug. Read enabled bindings by ascending `display_order`, breaking ties by slug. Gaps and ties are valid. Keep bindings across deployment changes and display only contributions from installed plugins, after Core. Domains with no bindings retain Core functionality. Display order does not affect plugin loading or Flyway migrations. Domain administration covers plugin bindings and their order. Tenants cannot rearrange menus.

#### Built-in and custom resources

Both use Angular dependency injection. The host adds the providers returned by the registration functions to `ApplicationConfig.providers`. Each resource has a token and a consumer.

| Resource | Injection token | Registration function | Consumer |
| --- | --- | --- | --- |
| Routes | Angular Router’s `ROUTES` | `providePluginRoutes` | Angular Router |
| Menus | `pluginMenus` | `providePluginMenu` | `Navigation` |
| Translations | One injection token per dictionary | `providePluginTranslations` | Plugin components |

`biz-example` supplies routes, menus and translations. Its entry point calls `defineTranslations` and supplies the result as the `value` of a `translations` resource.

```typescript
export const translations = defineTranslations({
  en: {
    'records.empty': 'No example records yet.',
  },
  'zh-CN': {
    'records.empty': '暂无示例记录。',
  },
});
```

The host checks that all languages have matching keys and rejects duplicate token registrations. Each dictionary has its own token, so two plugins can both use `records.empty` without adding slug prefixes. Core maintains its own dictionary separately.

Components use `readonly text = injectTranslations(translations)` and render `{{ text()['records.empty'] }}`. The host provides a signal that follows `activeLanguage`. TypeScript checks keys against the English dictionary. A plugin can use `ErrorKey<typeof translations.messages.en>` to select its own error keys.

#### Core resources and business domains

Core is always available and skips business plugin discovery. It uses the same functions as plugins to define, register and inject translations. For example, Core registers the shared request error dictionary and exposes error classification and localized text through `requestErrors` in `plugin-api`. Callers handle business cases first and use `resolve(error)` for a fallback message key. The platform need not register or interpret individual business API error codes.

A business domain may customize only items that Core explicitly opens for customization. Lookup checks the current domain first and falls back directly to Core. Other domains and plugin registration order have no effect.

## 6. Deployment scope and tenant access across the stack

### 6.1 Build time: what ships

Run the Maven Wrapper in `backend/` to build a single `platform-server/target/davidia.jar`. The build machine needs a JDK, Node.js and pnpm (or Corepack). The deployed JAR requires no Node.js runtime. Core and the admin shell always ship together.

| Maven command | Business dependency | Frontend build invoked automatically |
| --- | --- | --- |
| `./mvnw package` | None | `pnpm build` |
| `./mvnw -Pexample package` | `biz-example` | `pnpm build --plugins=biz-example` |

During `prepare-package`, Maven writes the server’s runtime dependency tree to `target/runtime-dependencies.json`. The `package-admin-web.mjs` script selects `biz-*` artifacts in the server’s Maven group, checks their matching `@davidia/biz-*` dependencies in the admin workspace, then runs `pnpm install --frozen-lockfile` and the frontend build. A missing counterpart fails the build. A profile may select several modules. Registering a frontend package alone does not ship it.

Maven mirrors `frontend/dist/admin-web/browser/` into the server’s `target/classes/static/`, removing files left by previous builds. Keep backend endpoints under `/api` and `/api/**`. GET and HEAD requests outside this namespace allow anonymous access. Spring MVC resolves controllers and static files first. Only unresolved GET or HEAD requests that explicitly accept `text/html` fall back to `index.html` for Angular routing. Missing files with a recognized media type still return 404 regardless of their directory. The pnpm commands in §5.6 remain available for independent development.

### 6.2 Tenant workspaces and Example

Accounts with both domain administration and tenant membership land in domain administration first. Domain administration requires no active tenant and hides the switcher. A workspace lists only eligible tenants and hides the switcher when only one qualifies. The server returns the current member’s effective permission keys. Menus and route guards use these keys for visibility. The backend independently authorizes direct requests. On a switch, rotate the session, clear the previous tenant’s page data and reject requests using a stale context.

Example uses the `admin` account at `example.localhost` to illustrate how one member’s permissions differ across tenants. The sample migration seeds two tenants only if the default demo domain has no Example plugin binding. Both memberships have `TENANT_ADMIN`. Packages and business roles determine access to tracks.

| Tenant | Packages | Business roles | Available actions |
| --- | --- | --- | --- |
| 湖畔工作室 | Base and add-on | Operations and analyst | List, create and delete tracks and view counts by artist |
| 山谷电台 | Base | Listener | List this tenant’s tracks. The base package allows creation, but the listener role does not. |

`POST /api/me/workspace/{tenantId}` verifies membership and returns effective permission keys in plugin order. The browser remembers the selection per domain and account. Retries retain the requested tenant. If it is no longer accessible, keep the current tenant if available, then fall back to the first accessible tenant. Switching tenants reloads the current route and query parameters with the replacement token. If the new tenant lacks access, open the first available business menu item. If none are available, show an empty workspace and keep tenant switching available. The UI reads permissions when opening a workspace. Each business request checks current grants independently.

The plugin contributes `/biz/example/records` and `/biz/example/report`. Their menu items and routes require `example:record:read` and `example:report:read` respectively. Create and delete actions require `example:record:create` and `example:record:delete`. Endpoints under `/api/plugins/example/tenants/{tenantId}` verify the active tenant in the session and scope reads and writes by both domain and tenant.

Run the [example SQL](examples/tenant-records.sql) in MySQL 8. The fixtures exist only for this query. It assumes a verified domain session and takes package grants and role assignments as inputs. Every row should return `passed = 1`.

| Scenario | Expected outcome |
| --- | --- |
| Account 7 has a reader role in A and B. Only A has a package. | Only record 501 is visible in A. B hides the menu and denies direct requests. |
| Account 8 holds only `TENANT_ADMIN` in A. | It can manage members. Reading records requires an explicit reader role assignment. |
| Inactive member, missing membership or wrong domain | Deny access even if the client still shows a stale menu. |

The SQL demonstrates permission intersection and data isolation. Integration tests must also cover member sign-in, rejected stale writes after a switch, immediate loss of access on cancellation of the last package and restoration of the original role’s access when the package is granted again.
