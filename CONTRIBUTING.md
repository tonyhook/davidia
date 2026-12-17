# Contributing to Davidia

[Architecture](docs/ARCHITECTURE.md)

Start a review by asking what problem the change solves, who owns the behavior, and how to verify it independently. Then read the classes and methods. This guide covers the platform, business plugins, clients, build scripts, and tests. The architecture guide describes the intended design. Distinguish what a change delivers today from what the project plans to support later.

## Review checklist

- [ ] Can I describe and verify this commit independently?
- [ ] Does each rule live with its owner, and can I follow the main calls from top to bottom?
- [ ] Are identifiers, access checks, and data scopes correct on both reads and writes?
- [ ] What happens on failure, cancellation, retry, or a change of identity?
- [ ] Are tests, translations, documentation, and dependencies in the right commit?
- [ ] Have I checked the final diff for accidental formatting, generated files, and secrets?

## 1. Scope the change

- **One concern per commit.** Describe the behavior in one sentence. Include its tests, required dependencies, and configuration examples. Separate unrelated renames, formatting, and tool upgrades.
- **Split work into verifiable steps.** For example, start with a provisioned domain and administrator and verify sign-in through the correct entry point. Add the domain management API next, then its UI. When reading and displaying existing data is useful on its own, it can ship before editing. Include reproducible fixtures or bundled resources in the relevant commit.
- **Consider reviewing shared capabilities separately from their first consumer.** Plugin assembly, HTTP infrastructure, and authentication have distinct responsibilities. Remove the later commit mentally. Can you still build and verify a complete behavior in the earlier one?
- **Implement only guarantees the system can uphold.** State the limits of identity verification, ownership, and revocation. Avoid guessing business rules or adding layers, interfaces, and configuration services for hypothetical extensions.

## 2. Names and reading order

Names should describe what an object represents or does. Use the same term for the same concept in constructor parameters, fields, local variables, and tests. For example, use `access` consistently for an injected `EntryAccess`. Distinguish error messages, HTTP requests, and a request error handler instead of calling all three `requests`.

- Check the responsibility behind the name. Hostname normalization transforms a string. Entry resolution also identifies the global entry point or a business domain. Code serving both must handle the absence of a business domain.
- Share definitions when their meaning, visibility, and reasons to change coincide. Identical fields can have different confidentiality requirements. Identical button labels may need different translations.
- Prefer existing types and standard constants such as `HttpMethod.HEAD.matches(method)`, `HttpHeaders.IF_NONE_MATCH`, and `HttpStatusCode.Unauthorized`. Name limits and timeouts by purpose or unit. Derive a prefix length from the prefix itself. Keep obvious literals when a name would add no information.
- Represent structure with types. Pass account and domain information in a typed principal instead of encoding a string and parsing fields by position. Prefer named columns when mapping query results.

### Member order

Reread the whole class whenever you add or move a method. Include nested types and test classes in this review.

1. Start with constants, fields, and constructors. Preserve initialization dependencies, particularly Angular injection and Signal initialization.
2. Lead with the main entry points. Show the primary policy first in configuration classes. In controllers, place endpoints before exception handlers.
3. Group related operations in workflow order. Keep overloads together. Preserve the relative order of corresponding operations across the controller, service, and repository.
4. Put callers before helpers. A dedicated helper can follow its caller directly. Place shared validation, conversion, and cleanup after their callers. Reading order takes precedence over alphabetical order, visibility, and static modifiers.
5. In tests, place setup and teardown first, followed by test cases, fixture builders, and assertion helpers.

For example, a reader should be able to follow authorization from `authorize()` through `allowed()` to `profile()`. In the client authentication service, show session restoration, sign-in, cancellation, and sign-out before the requests that implement them.

## 3. Formatting and tools

| Scope | Convention | Enforcement |
| --- | --- | --- |
| All files | UTF-8, LF, final newline. Use CRLF for `.cmd` files. | Root `.editorconfig` |
| Java, backend XML and SQL | Four spaces, 96 columns for Java and 100 for XML and SQL | Java uses the Davidia Eclipse profile and Spotless |
| Frontend | Two spaces, target width of 100 columns, single quotes and trailing commas in TypeScript | ESLint and Prettier with the Angular parser for HTML |

- Always use braces for conditional branches and loops in Java, TypeScript, and JavaScript, including single-statement bodies and early returns.
- Put each Java enum constant on its own line. Break long conditions by meaning. For example, separate format, width, and height checks. Extract a named validation method when unrelated conditions obscure the decision.
- Group statements by task within a method. Separate groups with one blank line. Keep an operation next to the checks that directly concern it. In tests, separate setup, execution, and verification where helpful, or group by scenario. Short methods with a single purpose can stay in one block.
- Let the repository formatters wrap arrays, parameter lists, and call chains. Treat line widths as targets. Preserve URLs, identifiers, and readable expressions. When a Java call chain wraps, prefer starting continuation lines with `.methodName(...)` where the formatter allows it. If nested lambdas still make the chain hard to read after formatting, simplify the call or move the decision to its owner.
- For TypeScript object literals with two or more properties, put braces on separate lines and one property per line. A single property can stay inline. This rule excludes destructuring and named imports. Use dot notation for ordinary static properties and brackets for dynamic keys or translation keys containing dots.
- Comments should explain constraints, rationale, and details that are easy to break. Remove stale comments. Reviewers still need to check member order, names, ownership, and the logical grouping of conditions.

## 4. Backend and data access

Organize code by domain. Small domains can share one package. Prefer package-private visibility and expose explicit contracts across modules. Inject required dependencies through constructors.

| Layer | Responsibility | Review question |
| --- | --- | --- |
| Controller | Parse HTTP requests, read the authenticated principal, and return responses | Does it delegate SQL, transaction management, and authorization policy? |
| Service | Apply business rules, coordinate operations, and define transactions. Express failures without HTTP types or status codes. Map them in controllers or controller advice. | Will a failed operation leave consistent data? |
| Repository | Execute parameterized SQL, scope queries, and map results | Do both reads and writes include the required domain and tenant restrictions? |
| Security configuration | Declare which rules apply to each request | Does the authorization component extract context and make the decision? |

- Startup tasks can coordinate repositories directly. Keep a locking read and its update in the same transaction. A database rollback cannot undo changes to memory, files, or external systems.
- Prefer immutable Java records for read-only data. Name models by purpose. Introduce a dedicated request, response, or projection when boundaries, exposure, or reasons to change differ. Separate credentials from public profiles.
- Extract service interfaces for independent contracts or multiple implementations. Introduce a DAO when aggregates genuinely share distinct table access logic. Avoid copying the same fields at every layer.
- Coordinate modules through public contracts or domain events. Keep writes that must commit atomically in one transaction. Dispatch external notifications after commit and keep slow external operations outside database transactions. Test duplicate deliveries, recovery, and concurrent claims for retryable jobs.

### HTTP and identity boundaries

- Use `GET` for reads, `POST` with `201` and the new resource for creation, and `PUT` for complete edits. Give partial `PATCH` operations small, dedicated requests. Return `204` for successful `DELETE` operations with no body. Follow the shared `ProblemDetail` contract for business errors.
- Account IDs identify accounts. Usernames are sign-in credentials. Do not merge accounts based on a phone number or UnionID. Verify the entry point, principal, and session on the server. Evaluate global administration, domain administration, and tenant membership separately.
- Derive access scope from the trusted session and configured entry point. Client-supplied IDs, menu visibility, and route guards cannot establish authorization. Apply the relevant isolation boundaries to queries, writes, and cache keys.
- Keep passwords, hashes, and session tokens out of logs, exceptions, and public profiles. Check generated `toString()` methods. The authenticated session principal must not carry password hashes.
- For cacheable resources, test hostname isolation, missing resources, `HEAD`, and conditional requests. Avoid loading large objects when metadata suffices. Distinguish API responses, static resources, and Angular navigation fallback.

## 5. Modules, plugins, and migrations

- Core must provide platform capabilities without any business plugins. `platform-core` owns shared contracts, `platform-server` assembles modules and infrastructure, and `biz-*` encapsulates business behavior. Core must not depend on a specific business plugin.
- Declare dependencies in the module that needs them when the first use appears. The launcher selects deployment-wide implementations. Plugin-specific integrations travel with the plugin. Avoid loading a full starter for a hypothetical feature.
- Plugins, business domains, and tenants have independent identities. Plugins describe their identity and resources. The host discovers, validates, and registers them. Reject duplicate, reserved, or mismatched slugs. A plugin declares only the resource types it provides.
- Maven determines the production build scope. Match frontend and backend plugins by slug. For `example`, use the `biz-example` module, the `@davidia/biz-example` package, and the `/biz/example/` route prefix. Direct imports of optional business implementations from the host or other plugins bypass build selection.
- Plugins declare permissions and resources through extension contracts. The host applies shared security rules. Define resources near their owners and register them centrally where useful. When adding a resource type, check the type declaration, registration function, injection token, and consumer together.
- Flyway migrates Core first, then installed plugins in slug order. Each module owns its history table. Version SQL and Java migrations together. Do not gate migrations on the hostname or call a specific version’s `migrate()` manually.
- Deliver seed data through the owning module’s migrations. Include scripts, code, and required assets in the same commit. Prefix business tables by plugin. Avoid physical foreign keys and joins between plugins. Evolve released schemas through subsequent migrations.

## 6. TypeScript, Angular, and UI

### Imports and dependencies

1. Start with Angular including Material and CDK, then other external dependencies, `@davidia/*`, application aliases, and relative paths. Skip empty groups and separate groups with one blank line. Sort paths naturally within each group, ignoring case.
2. Merge compatible imports from the same module. Put runtime values before types, sorting each set by local name. Use `import type` for type-only declarations and `import { Component, type OnInit }` for mixed imports. Preserve runtime imports for dependency injection.
3. Preserve the execution order of side-effect imports. In the admin console, use `@core/*`, `@shared/*`, and `@features/*` across application areas. Use `./` within the same directory.
4. New applications and packages inherit shared compiler options and join the frontend root `tsconfig.json` via `references`. Exclude tests from application compilation. Sort dependencies by package name and update the lockfile with pnpm.

### State, interaction, and styling

- Keep features independent even when their pages look alike. Extract shared behavior only when its meaning is stable across features.
- Use strict types, Signals for state, and `computed` for derived values. Check cancellation, duplicate submissions, and out-of-order responses. Late responses must not restore an old identity or overwrite new state after sign-out or account switching.
- Centralize session transport and timeouts in the HTTP infrastructure. Handle operation-specific errors first, then fall back to shared request errors. Limit error key types to the keys each caller can handle.
- Prefer standard Angular Material components, themes, and Material 3 semantic variables. Establish hierarchy through layout, spacing, and typography. Keep component styles local and reserve global styles for themes and genuinely shared rules. Avoid `::ng-deep`.
- Keep instructional prose off the page. Put essential explanations behind a help icon next to the relevant control. Support keyboard and touch access. Keep validation errors and action results visible.
- Keep equivalent actions consistent across pages. Check narrow screens, light and dark themes, keyboard interaction, accessible names for icon buttons, and loading, empty, and failure states. Follow system language and appearance by default. Apply explicit choices immediately and persist them.

### Workspace theme

- Keep layout and feature-specific exceptions in page styles. Add a rule to the workspace theme only if unrelated plugins should inherit it too. Keep business selectors out of the theme.
- Start with Material defaults, then try system theme settings and component overrides in that order. Use CSS only for remaining gaps. Avoid `!important`, `::ng-deep` and selectors tied to Material internals.
- In `src/styles/_workspace.scss`, expose only `theme`. Group rules by design concern or control in private mixins. Keep responsive rules with their control and briefly explain the design reason for each customization. Introduce shared variables only when a concrete need arises.

### Internationalization

- Give each independently translatable message a complete key. Use English lowerCamelCase segments for owner, context, purpose, and meaning, as in `auth.login.errors.missingCredentials`. Use `shell` for the application shell and `plugins.<slug>` for plugins.
- A sign-in username label and a profile username label can evolve independently. Share a key only when future wording changes should apply to both. Preserve keys when components move or wording changes without a change in meaning.
- Update all languages together. Store keys and named parameters in state and resolve them at render time. Avoid concatenating translated fragments. Handle plurals by locale. A language change should also update errors already on screen.

## 7. Verification and commits

Run the relevant checks from the repository root. When changing plugin assembly, verify both the platform alone and the example plugin. Use the commands available at the revision under review. If pnpm is available only through Corepack, replace `pnpm` with `corepack pnpm`.

```sh
(cd frontend && pnpm install --frozen-lockfile && pnpm format:check && pnpm test)
(cd backend && ./mvnw verify)
(cd backend && ./mvnw -Pexample verify)
git diff --check
git diff --cached --check
```

- Run `pnpm format` in `frontend/` or `./mvnw spotless:apply` in `backend/` to apply formatting. Running Prettier alone in an editor skips ESLint. Inspect the diff and exclude unrelated changes.
- Include independent tests in the commit that introduces a feature. Prepare test data with fixtures or existing APIs so the tests can run without later commits.
- Cover the successful path and the boundaries most likely to fail. For authorization, consider the wrong host, identical usernames, cross-tenant access, and stale sessions. For migrations, check a fresh database, upgrades, and repeated startup. Use isolated test data.
- Check untracked files, the staging area, and the final commit diff. Keep real configuration, initial passwords, secrets, local preferences, generated directories, and build output out of version control. Commit sanitized templates only. Keep development proxies and local ports out of production entry points.
- Use short-lived `feat/*` or `fix/*` branches and keep `main` buildable. Use `type(scope): summary` with a required scope and an English description of the behavior, for example `feat(auth): support business domain administrators`.
- Where history cleanup is appropriate, fold review fixes into the commit that introduced the behavior. Split mixed files by method or hunk. Back up before rewriting and verify commit order, the final tree, and the working directory afterward. Coordinate before rewriting shared history.
- Keep the README focused on long-term goals and core design. Put architecture decisions, deployment steps, and specialized rules in their respective guides. Use the default filename for English and `.zh.md` for Chinese. Update both editions and link to the matching language. Check that each link target exists in the commit that adds it.
