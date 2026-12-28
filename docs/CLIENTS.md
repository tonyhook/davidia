# Clients and deployments

[简体中文](CLIENTS.zh.md)

A district and an individual school can publish running Mini Programs from the same sources. The business domain operator chooses the deployment configuration and the schools each release serves. The [admin console](AUTHORIZATION.md) retains its account namespaces, memberships and workspace authorization outside client registration.

## From source to release

| Role | Responsibility |
| --- | --- |
| Business plugin developer | Declare clients and supported platforms. Define business APIs, consumer identities, sessions and resource access rules. |
| Business domain administrator | Use the primary entry and domain workspace to register consumer API hosts, deployments and tenant coverage, and manage hosted credentials. |
| Client developer | Set the plugin slug in source. Configure the API endpoint and public deployment key for each release. Set the AppID in the WeChat project. |

A client identifies a codebase by a stable slug local to the plugin. A plugin can declare zero or more clients. Monitoring and collection tools can be separate Mini Programs. One mobile codebase can support both iOS and Android with separate deployments. Desktop browsers, mobile browsers and the built-in WeChat browser share the `WEB` platform. A single deployment can adapt to the capabilities of each browser. The console, distribution channels and campaign builds need no extra deployments. Products, branding and cross-platform relationships belong to the plugin.

## Registration and tenant coverage

- `client_deployment` stores the domain, client slug, platform, name, enabled flag, edit version and globally unique server-generated UUID `deployment_key`. Names are unique within a domain, client and platform. Only the name, enabled flag and tenant coverage are editable. They share one version. Deployments cannot be deleted or transferred. Website URLs, bundle IDs and Android application IDs need no registration.
- `client_deployment_tenant` links deployments directly to tenants. Creation and edits require at least one existing tenant. Check domain ownership through each tenant's namespace. Commit changes atomically and reject stale versions and foreign tenants. A school can use both a district Mini Program and a dedicated client. Even a single operator provisions a tenant manually. Coverage leaves membership grants and permission packages unchanged.
- Suspending a tenant preserves the link and blocks access to that tenant. Suspending all tenants leaves the deployment flag unchanged. A disabled deployment or domain, missing plugin, withdrawn client or unsupported platform blocks deployment access. Retain configuration, mark unavailable entries and reject new registrations against missing declarations. Recheck the original state when support returns.
- WeChat Mini Programs require an AppID and AppSecret at registration. AppIDs are immutable and unique across managed credentials. Replace secrets separately. Other platforms initially require no external credentials.

## Routing requests to plugins

Register admin and consumer entries separately. Normalize consumer hostnames and enforce uniqueness within the consumer registry across domains. An admin hostname can also serve consumer requests. Each host exposes only registered entry types. All consumer hosts of a domain serve all its deployments and may coexist during migration. Resolve the host by entry type and reject unknown or mismatched domains.

| Request | Host-supplied path | Checks |
| --- | --- | --- |
| Console business API | `/api/biz/{slug}/**` | Admin entry, console session and existing workspace rules |
| Managed consumer API | `/api/client/{slug}/**` | Consumer host, plugin ownership, active deployment and `X-Deployment-Key` |

Controllers declare relative paths. The host prefixes them by owning plugin and rejects mappings outside the assigned namespace, unclassified plugin mappings and conflicts at startup. Preserve existing Example console URLs. These checks catch assembly errors in trusted plugins.

Consumer requests use a separate security chain that ignores console sessions and leaves `Authorization` to the plugin. Anonymous requests also require a valid deployment. The public key identifies a deployment and cannot authenticate a caller. Neither of the following checks requires membership or role queries.

1. Obtain the deployment validated for the current plugin to sign in, list public activities or select a school.
2. Before accessing school data, check that the target tenant is active and covered. The plugin still enforces resource rules such as family relationships and scopes reads, writes and caches accordingly.

Plugins control which clients may use individual endpoints. They own consumer sessions and revocation. Deployments have no consumer session version. The platform never merges identities by phone number or UnionID. External identity mapping is deferred until needed. See the [identity model](IDENTITY.md).

## WeChat integration and credentials

`davidia-wechat` is a standalone Maven library. Supply credentials to obtain a lightweight immutable `WechatClient`. A CMS stores its own distribution channel credentials. For managed deployments, the Core integration resolves credentials from a validated deployment and calls the same library without exposing the managed secret to the plugin. The library has no dependency on Core, business tables or Redis and requires no business plugin registration.

| WeChat endpoint | Purpose |
| --- | --- |
| `/cgi-bin/stable_token` | Validate credentials and obtain a server token |
| `/sns/jscode2session` | Exchange a login code |
| `/wxa/business/getuserphonenumber` | Retrieve an authorized phone number |
| `/wxa/getwxacodeunlimit` | Generate a Mini Program code with scene, page, path validation and environment options |

The shared service reuses HTTP connections and supports configurable endpoints and timeouts. Cache tokens per credential within the process, refresh on demand and evict idle entries. Under the refresh lock, compare the failed token with the current one and reuse a concurrent refresh. Retry once only on explicit token invalidation when replay is safe. Clients hold no tokens. Distinguish protocol failures, timeouts and error bodies from image endpoints. Exclude secrets and tokens from logs and exceptions.

Validate new credentials in normal mode outside the write transaction, bypassing cached tokens. Recheck ownership and concurrency inside the transaction and save ciphertext in `wechat_credential`. Use an external encryption key file and bind authenticated ciphertext to the deployment to prevent substitution. Missing or incorrect encryption keys block credential operations and preserve existing data. Failures leave no partial registration or overwritten secret. After commit, new requests use the new credentials and late refreshes cannot pollute the new cache. Secrets are write-only. Failures leave the operator's enabled flag unchanged.

## Independent delivery

The optional WeChat SDK builds plugin paths and supplies the deployment key. Plugins define payloads and session protocols. The [Example Mini Program](../example/miniapp/README.md) includes standalone source code and a configuration template. It demonstrates anonymous access, WeChat sign-in, tenant selection within the deployment’s scope, viewing visit records and signing out. Other platforms support deployment registration without a bundled SDK.

Independent traffic services may keep their own hosts and protocols. Plugins choose the data or messaging mechanism that connects them to managed components. External service configuration, automated releases, monitoring and business asset management fall outside the scope of client deployment management.
