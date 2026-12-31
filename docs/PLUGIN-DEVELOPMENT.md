# Business plugin development

[简体中文](PLUGIN-DEVELOPMENT.zh.md)

Run [Example](../example/README.md) and switch languages on the records page. Follow the empty list message through the plugin and the application that hosts it.

## Independent workspace

From the Davidia repository root, export Example to a new sibling directory.

```sh
platform=$(pwd)
mkdir ../records-demo
git archive HEAD:example | tar -xf - -C ../records-demo
cd ../records-demo
./use-platform "$platform"
./build
```

The export contains Example from the current commit. The next build reads the linked platform sources, including uncommitted changes. To pin a version, link to another Davidia worktree checked out at that revision.

## Registration

The plugin decides when to create a platform account. A mini program can verify an OpenID and manage the visitor’s session, permissions and data locally. No platform grants apply at that stage. When platform access is needed, the plugin can ask the visitor to sign in to an existing account before verifying and binding another credential under its own policy.

Independent registration in a mini program and the console can create two accounts for one person. Plan for that outcome. For example, staff can sign in before claiming an invitation. Davidia will never merge accounts or transfer grants or data based on a matching phone number. See the [account and identity model](IDENTITY.md).

## Backend permissions

Place console API controllers in the plugin entry class's package or a subpackage. Use disjoint packages for different plugins. Mark each controller with `@BusinessRestController` and declare a relative path such as `/tenants/{tenantId}/records`. The host adds `/api/biz/{slug}` for the owning plugin, giving Example the full path `/api/biz/example/tenants/{tenantId}/records`. Startup checks ownership and mappings. The prefix scopes the route. Each endpoint still checks the workspace authorization it requires.

[ExamplePlugin](../example/backend/biz-example/src/main/java/cc/tonyhook/example/plugin/ExamplePlugin.java) implements `BusinessPlugin`. `descriptor()` supplies an identifier, name and version. `permissions()` and `clients()` list permissions and clients separately. Both lists default to empty. The plugin uses `Permission.Scope.TENANT` for record access. The platform registers the relative permission `record:read` as `example:record:read`. The records endpoint calls `PluginAccess.requireTenantMember` with the requested tenant ID and the same `ExamplePlugin.READ_RECORDS` permission used at registration. Davidia checks the active workspace and current grants and returns the domain, tenant, member and user IDs. Scope data access to those IDs. Use the `requireTenantMember` overload without a permission for membership alone without querying roles or packages, and `requireBusinessUser` for domain permissions.

Declare consumer permissions in `permissions()` using `Permission.Scope.CONSUMER`. The relative key remains `resource:action`. The host registers it as `{slug}:consumer:resource:action`. Package selection makes an operation available to a tenant. It grants no individual access and cannot authorize console menus or `PluginAccess` calls. The plugin handles consumer authentication, sessions and resource checks.

Call `ClientAccess.requireClientDeployment` to obtain the current deployment. The overload with a tenant ID also requires coverage of that enabled tenant. `coveredTenants` lists enabled tenants covered by the deployment. `ManagedWechatService.requireWechatClient` returns the managed WeChat client for the current deployment.

For host-managed WeChat credentials, declare `davidia-wechat` explicitly and import `ManagedWechatService` from `cc.tonyhook.davidia.wechat`. Example uses `provided` because the host supplies the library at runtime. Plugins without WeChat can depend on `davidia-plugin` alone.

The host injects `PluginAccess` and `ClientAccess` bound to the calling plugin. `ManagedWechatService` accepts only the current deployment of this plugin. Core manages tenants and workspace selection. Console plugins pass the requested tenant ID to `requireTenantMember` to verify the active workspace, then scope business resources to the returned tenant and member IDs.

The route uses the same relative key in `permission`. Its `menu` supplies a label and icon. The host filters menus by effective permission and checks again on navigation. After revocation, the next records request from an open page receives HTTP 403.

Declare `permission` on every top-level plugin route, including routes without a menu. Use `permission: null` only when users of the plugin may view the page without an additional grant. The optional `audience` applies to both menu visibility and routing. Use `audience: 'TENANT_ADMIN'` for one audience or `audience: ['BIZ_ADMIN', 'TENANT_ADMIN']` to accept either. Any declared permission is still required. Workspaces can differ within one plugin. Each endpoint must check the target and current grants independently.

## Hosted consumer grants

Inject `ConsumerAccess` and call `register(scope, directory)` once at startup. Use `ConsumerAccess.IdentityScope.TENANT` or `ConsumerAccess.IdentityScope.BUSINESS` to declare identity ownership. For individual grants Core calls `subject(tenantId, key)` for one user. Return `Optional.empty()` for unknown or out-of-tenant subjects. Supply a stable, never-reused key, human-readable description and enabled status. Keys contain 1–128 printable ASCII characters excluding spaces and are case-sensitive. Throw on lookup failure to distinguish an outage from an empty directory.

Hosted authorization and the hosted console are independent choices. Omit `consumerUsers` to supply your own console. For the Core user list implement `ConsumerProfiles`. Return supporting columns with unique keys and localized labels in display order from `fields()`. The plugin decides which fields identify a subject. Implement `search` for tenant-scoped paging, sorting and search across all displayed fields. Each `Profile` supplies a key, display name, enabled status and values keyed by supporting column.

Register optional `create`, `edit` and `remove` component loaders under `BusinessPlugin.consumerUsers`. Core shows registered actions. An empty object enables the list and grants alone. Actions can reuse the same component.

The plugin dialog receives `ConsumerFormContext` via `MAT_DIALOG_DATA`. It provides the action title `title` in the language active when opened, the tenant ID and, for editing or removal, the subject key. The plugin loads the entity, handles field dependencies and validation, and calls its own endpoints. Check `requireAdministrator(tenantId)` and ownership on every server read and write. Close without returning a result. Core refreshes the current list on close. The plugin provides feedback on success or failure.

Ordinary edits require no notification. For suspension or reactivation, verify administrator access, persist pending status in the local transaction and call `ConsumerAccess.setEnabled(tenantId, key, enabled)` after commit. Serialize delivery per user and retry only the latest state. Block suspended users in the plugin and return `Subject.enabled=false` from the directory. Core preserves grants and reevaluates them under current rules on reactivation. When a tenant administrator permanently deletes a user, the plugin backend calls `ConsumerAccess.retire(tenantId, key)` to remove grants in that tenant. The operation is idempotent. Never reuse retired keys.

For each client request, use the verified session to confirm the subject exists, belongs to this tenant and remains enabled before calling `resolve(tenantId, key)` with its stable key. Core does not query the plugin directory. Without a grant record, `active` is true and the permission set is empty so the plugin can evaluate its own resource scopes. The platform checks deployment coverage and returns the authorization status and qualified permission keys. Only proceed to permission and resource checks when `active` is true. Deny restricted actions on failure. See [business user authorization](BUSINESS-USERS.md).

## Registration and packaging

Put the fully qualified name of one declaration class in `src/main/resources/META-INF/services/cc.tonyhook.davidia.core.plugin.BusinessPlugin`. Give it a public no-argument constructor, keep it free of `@Component` and limit it to static declarations.

Copy the [biz-example packaging configuration](../example/backend/biz-example/pom.xml). The `package-business` execution bundles business classes and runtime libraries. The [server POM](../example/backend/example-server/pom.xml) selects each archive at runtime scope and excludes all transitive dependencies. Use `@DavidiaHost` on the entry point. Rerun `./use-platform` whenever the platform path or modules change. Both `./build` and `./launch` package the plugins.

Spring is private by default. Example can borrow the matching web stack with `-Ddavidia.framework.scope=provided`. If another runtime dependency brings Spring Core, packaging completes the private stack to avoid mixing two Spring installations. Sharing requires versions compatible with the host.

## Startup and configuration

The declaration package and its descendants are the component and entity scan roots. Keep the entry point outside. Preserve existing `ApplicationRunner`, `ApplicationReadyEvent` and `@EnableScheduling` code. Jobs can run before runners finish. Each replica schedules independently. Close resources you create. Class loaders isolate trusted code. JVM-wide state is shared.

Set `app.server` in `conf/plugins/reading-room.yml` on the server to keep using `@Value("${app.server}")`. Plugins can reuse keys. Keep deployment settings and secrets on the server.

## Business database

The Example plugin needs no separate business database. Its host still requires MySQL and Redis. Add `spring-boot-starter-data-jpa`, a driver, `spring-boot-starter-flyway` and the matching Flyway database module as needed. Put the first migration in `src/main/resources/db/migration/V1__create_books.sql`. Set a distinct `spring.flyway.table` when sharing a schema. For Redis add the starter in the plugin as well. See [server setup](SERVER.md#32-mysql-configuration).

## Admin page

The [plugin entry point](../example/frontend/packages/biz-example/src/index.ts) supplies the relative route `records` and translations in English and Chinese. The [application entry point](../example/frontend/apps/admin-web/src/main.ts) passes the plugin to `bootstrapAdmin`. The host mounts the page at `/biz/example/records` and loads its component on demand.

Enable `resolveJsonModule` in the application's TypeScript configuration. Import `dependencies` from its own `package.json` and pass it as the first argument to `bootstrapAdmin`. The second argument maps package names to plugins in menu order, for example `{ '@davidia/biz-example': example }`. Register every `@davidia/biz-*` dependency. Applications without business plugins pass an empty object. Compilation catches missing entries. Startup checks the selection and plugin identities again. Server packaging also compares the Maven dependencies.

Business packages consume platform contracts through `@davidia/plugin-api`. The application entry point imports `@davidia/admin`. The shared ESLint configuration checks static imports, re-exports and dynamic imports with string literals in TypeScript files under `packages/biz-*/`. Keep relative paths inside the package. Server packaging runs these checks.

Edit both translations of `records.empty` and switch languages to see the changes. Update the expected messages in the translation test and run `corepack pnpm test` in the business workspace's `frontend` directory.

## Plugin identifiers

Use 1 to 32 characters, starting with a lowercase letter. Use lowercase letters, digits and single hyphens between nonempty segments. The reserved identifiers are `core`, `platform`, `iam`, `tenant` and `flyway`.

Use the application's Maven group ID for the business module.

## Starting a business from Example

For a new project called `orchard`, export a clean copy as above and rename it before running `./use-platform`. Restrict edits to your new project.

1. Rename `example.code-workspace`, `backend/example-server` and both `biz-example` directories to `orchard.code-workspace`, `backend/orchard-server` and `biz-orchard`.
2. Move Java sources and tests from `cc.tonyhook.example` to `cc.tonyhook.orchard`. Rename `ExampleApplication`, `ExamplePlugin` and their references. Update the server module and main class in `launch`.
3. Check the POMs, frontend packages, TypeScript configuration, descriptors, application entry points, page title, tests and VS Code tasks for `example` and `Example`. Keep platform coordinates, the `@davidia` scope, `platform` links and template rules such as `.env.example` unchanged.

Link the platform and refresh the lockfile in the new project. Regular builds check the lockfile, so commit the updated `frontend/pnpm-lock.yaml` with the rename.

```sh
./use-platform /path/to/davidia
(cd frontend && corepack pnpm install --lockfile-only --no-frozen-lockfile)
./build
java -jar backend/orchard-server/target/orchard.jar --spring.config.additional-location=file:./conf/application.yml
```

Follow the Example setup for MySQL and Redis. In Core, select `orchard` when creating the domain. If you chose `orchard.localhost`, follow the Example steps to grant a tenant member `orchard:record:read`. Enter the tenant as that member and open the [Orchard records page](http://orchard.localhost:8080/biz/orchard/records). Check the title, route and messages in both languages.
