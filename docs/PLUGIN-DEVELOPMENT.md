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

Call `ClientAccess.requireClientDeployment` to obtain the current deployment. The overload with a tenant ID also requires coverage of that enabled tenant. `coveredTenants` lists enabled tenants covered by the deployment. `ManagedWechatService.requireWechatClient` returns the managed WeChat client for the current deployment.

The host injects `PluginAccess` and `ClientAccess` bound to the calling plugin. `ManagedWechatService` accepts only the current deployment of this plugin. Core manages tenants and workspace selection. Console plugins pass the requested tenant ID to `requireTenantMember` to verify the active workspace, then scope business resources to the returned tenant and member IDs.

The route uses the same relative key in `permission`. Its `menu` supplies a label and icon. The host filters menus by effective permission and checks again on navigation. After revocation, the next records request from an open page receives HTTP 403.

The application depends on the business module in [example-server/pom.xml](../example/backend/example-server/pom.xml). [ExampleApplication](../example/backend/example-server/src/main/java/cc/tonyhook/example/ExampleApplication.java) selects the package to scan. The plugin uses the platform contracts without importing the application.

## Admin page

The [plugin entry point](../example/frontend/packages/biz-example/src/index.ts) supplies the relative route `records` and translations in English and Chinese. The [application entry point](../example/frontend/apps/admin-web/src/main.ts) passes the plugin to `bootstrapAdmin`. The host mounts the page at `/biz/example/records` and loads its component on demand.

The optional `audience` applies to both menu visibility and routing. Use `audience: 'TENANT_ADMIN'` for one audience or `audience: ['BIZ_ADMIN', 'TENANT_ADMIN']` to accept either. Any declared permission is still required.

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
