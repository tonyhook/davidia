# Davidia architecture

[简体中文](ARCHITECTURE.zh.md)

## Platform and applications

Davidia is a modular monolith. Each application combines a Spring Boot service and an Angular admin console. The service packages the console assets in a single JAR. A business can ship independently, or several plugins can share a JVM.

| Layer | Backend | Admin console |
| --- | --- | --- |
| Platform contracts | `davidia-api` defines plugins, permissions and clients | `@davidia/plugin-api` defines plugins, routes and translation resources |
| Runtime | `davidia-starter` configures platform components and serves the console | `@davidia/admin` provides the shell, routing and language preferences |
| Business plugin | Services, APIs and permissions | Pages, routes and translations |
| Application entry point | The server POM selects business archives | The Angular entry point passes selected plugins to `bootstrapAdmin` |

Davidia ships an application that uses only platform features. Example shares the platform libraries and owns its Spring Boot entry point, Angular workspace and release artifact. Both applications can compile the same platform sources directly.

## Business plugins

Each plugin implements one business. Libraries provide reusable capabilities. A shared identifier connects backend and frontend resources. For example, the backend of the `example` plugin declares the relative permission `record:read`. The platform registers it as `example:record:read`. The console mounts the relative route `records` at `/biz/example/records`. Other plugins can reuse these local names.

A plugin can declare operations for role-based access. Each key is unique within the plugin and belongs to either the business domain or the tenant scope. Operators and tenant members receive separate grants. The example declares record access at tenant scope.

At build time Maven resolves the server dependencies and the packaging step compares business modules with the console's declared packages. At startup the host reads the declarations in selected business packages and builds the permission catalog. When the browser loads the console, the shared entry point registers routes and translations for the selected plugins.

Each console page declares a path, access requirements and an optional menu entry. Menu filtering and direct navigation use the same requirements. Sections determine only ordering and separators. Features specify eligible plugins at registration so navigation stays independent of individual features. Additional plugin route guards still apply. The server authorizes each request independently.

The platform and host share the Spring Boot root context and Tomcat. After platform startup the host starts one independent Spring web context and DispatcherServlet per selected plugin in parallel. Plugins can reuse bean names. Each context has no parent and receives its own declaration, `PluginAccess` and `ClientAccess`. The host collects optional `PluginCapability<?>` implementations and binds their services to each plugin. Core provides `ManagedWechatService` by default.

Each plugin owns its class loader, configuration and bean lifecycle. By default plugins bring their own Spring dependencies. They can opt into a shared framework to reduce duplication. Contexts still own their instances. Plugin dependencies determine auto-configuration. Platform contracts, servlet interfaces and logging types cross the boundary and must agree. Private libraries may use different versions.

Only selected packages register declarations. Duplicate identities or malformed declarations prevent construction of an unambiguous permission catalog and invalidate the deployment. Once registered, a plugin can fail during configuration or startup independently. Isolation assumes trusted code. JVM globals, process termination and memory exhaustion can affect all businesses.

Platform security filters run first. After admission, requests to a plugin that is starting or failed to start receive 503. Ready plugins continue serving requests. A failed Core migration aborts platform startup. A failed business migration affects only its plugin.

Each plugin opens after its migrations, runners and synchronous ready listeners finish. The platform does not wait for all plugins to succeed. Shutdown stops incoming traffic, interrupts pending startup tasks, closes business contexts and finally releases platform services. Business code must respond to interruption. Resource owners close what they create. Borrowing a service does not transfer ownership.

## Joint deployment with Garden

Suppose records and reporting live in separate repositories and each can ship independently. To run both in one JVM with a shared admin console, create a separate deployment project. In this example we call it Garden.

Garden owns its Spring Boot application class, Angular workspace and build configuration. It imports shared libraries from Davidia and a backend plugin and admin package from each business repository. The server POM selects the plugins to load. The console entry point passes both plugins to `bootstrapAdmin`. The build produces a single `garden.jar` containing the console.

Each business repository retains its implementation. If reporting needs to scale independently, build it with its own application entry points and remove the reporting plugin from Garden's backend and frontend dependencies and entry points. Davidia and the records plugin can remain unchanged.

## Business domains and tenants

A business domain is a running instance of a plugin. Each domain runs one plugin, and each plugin can have at most one domain per deployment. Garden can host two domains, one for each plugin. The plugin slug permanently identifies the domain. Operators can change the display name and hostname.

A domain can have several account namespaces. Each account and tenant belongs to one namespace. Tenants can share the primary entry point. A customer that needs separate branding and accounts can use a dedicated namespace.

For example, two schools can be tenants in the same domain. A teacher who accepts both schools’ invitations with one domain-owned account might manage records at one and only read them at the other. Switching schools keeps the account and changes the active membership, roles and data scope.

### Administrative responsibilities

- `GLOBAL_ADMIN` handles platform IT, including creating, configuring and disabling business domains. Domain creation provisions the first `BIZ_ADMIN` in the same transaction. It grants no tenant management rights.
- `BIZ_ADMIN` creates, lists, edits, enables and disables tenants in its own domain. This grant is independent of `tenant_member`, so an operator can create the first tenant. The server scopes tenant queries and updates to the domain in the session.
- Neither role grants access to tenant business records. Tenant workspaces require active membership, with actions and records governed by tenant permissions and data scope.

### Permissions and data scope

Roles grant permissions to members directly or through groups. Data scope limits the records an action can affect. For example, a teacher with permission to read running records may be limited to the classes they teach. The platform checks membership and operation permissions. The plugin enforces record access within the active tenant.

Groups support bulk role assignments. See [Tenants and authorization](AUTHORIZATION.md) for the relationship between packages, roles and membership grants.

## Client source code and deployment configuration

A plugin provides client source code (`Client`). The business domain registers each [client deployment](CLIENTS.md) (`ClientDeployment`) separately. For example, a district and a school can publish WeChat Mini Programs from the same codebase for tracking student runs and use the same API endpoint. Each has its own WeChat AppID and deployment key.

The plugin slug is fixed in the source code. At release time, the developer configures the API endpoint and the public `deployment_key`. Requests carry the key in `X-Deployment-Key`. The server uses it to locate the deployment and check that the hostname and plugin match. The key does not authenticate the consumer. The server manages the WeChat AppSecret and the set of tenants served by the deployment. Operators can change either without republishing the client.

Developers can fill in the configuration manually or use a build tool to combine the deployment key from the deployment record with the selected API endpoint. Both approaches use the same configuration format and request protocol without changes to client or plugin code.

## Data and module collaboration

Operators choose endpoints, credentials and grants for MySQL, Redis and other resources. Coordinate table names, migration history, key spaces and permissions on shared servers. Plugin Spring configuration controls connections and transactions. The host does not police addresses or migrate business data. See [server setup](SERVER.md#32-mysql-configuration).

The platform manages accounts, tenants and memberships. Plugins own their resource assignments, store stable identifiers and read current state through platform services. Transactions commit locally. A plugin can configure resources after the platform registers a tenant. Unassigned resource access stays denied.

## Provisioning a business domain

At first startup, Core creates its entry point, account namespace and first global administrator. The domain list starts empty, even when the application includes the example plugin. Plugin migrations maintain only their own business data.

At the Core entry point, a global administrator selects an installed plugin without a domain, confirms the display name and supplies the hostname and initial administrator credentials. The domain, primary namespace, entry point, account and grant are created in one transaction. Any failure rolls back the entire operation. Hostnames must be unique and cannot use the Core hostname.

Disabling a domain keeps its plugin slug reserved. Removing the plugin preserves the domain, accounts and enabled setting. The business entry rejects new sign-ins and existing sessions until the plugin returns. Reinstalling the same slug restores access only for enabled domains. The console matches plugin routes only for the current domain.

## Entry branding

The sign-in page requests icons and illustrations by host. An enabled business entry falls back to the corresponding Core asset for each missing item. Unknown and disabled entries return no artwork.

Global administrators can preview assets and inspect generation status. When generation is configured and a new domain has a description, the server requests artwork in the background after the transaction commits. Assets are published together. Failed or expired jobs can be retried manually. Late results cannot overwrite a newer job. Provisioning and sign-in work without a generator.
