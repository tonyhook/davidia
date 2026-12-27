# Account and identity model

This guide covers account ownership, sign-in identities, access permissions and the account lifecycle in Davidia.

## Account boundaries

- Each regular account belongs to one business domain (Biz). Account IDs are never reused. Global administrators sign in separately and receive no tenant permissions by default.
- Username and password authentication is scoped to the entry namespace. Names can repeat across namespaces. Account ownership and namespace are fixed at creation.
- Tenant-owned accounts can join only their own tenant. Domain-owned accounts can join several tenants in the same namespace.
- At sign-in, Davidia verifies the credentials for the selected account. Two accounts can share a contact number without implying that they belong to the same person or granting either account access to the other’s permissions.

The account ID identifies the subject of grants and audit events. Plugins can manage consumer identities independently.

## Design constraints for credential binding

Model accounts separately from credentials so that an account can exist without sign-in credentials. When integrating external authentication, plugins must verify a credential and resolve its explicit account binding. Multiple credentials linked to the same account must confer the same grants within a workspace.

Within its authentication scope, a credential can belong to at most one account. Binding requires an explicit action and fails if the credential already belongs to another account. Davidia never merges accounts, follows credential links to collect grants, or redirects an old user ID to a different account.

Grants belong to the account in a specific scope. Adding or removing a credential leaves grants intact. Revoking a credential must end sessions established with it. Other sessions remain subject to their own validity checks. Disabling the account ends all its sessions.

## Access control

Deployment initializes the Core `GLOBAL_ADMIN`. A single transaction creates a business domain, its primary username namespace, its entry, its initial local account, and its `BIZ_ADMIN` grant. When provisioning a tenant, the domain administrator creates a tenant-owned account or selects an active domain-owned account in the chosen namespace. Provisioning, the first membership and the `TENANT_ADMIN` grant share one transaction. Each scope can check its own grants without knowing who provisioned it.

Only domain-owned accounts in the primary namespace can receive `BIZ_ADMIN`. Administrators manage the entire Biz from its primary entry. This role grants neither sign-in at other entries nor tenant membership.

An account may hold zero, one, or several roles. The entry point determines the username namespace. Each grant applies only within its assigned scope. Creating a child scope grants no access to it. For example, Core and a soundtrack business can each have an `admin` account with independent credentials and grants.

For example, a content editor on a digital avatar platform signs in to the console and receives an editing role through tenant membership. The editor needs no administrative privileges. A tenant administrator can also receive business roles through the same membership.

The `BIZ_ADMIN` for each domain manages [domain operations](ARCHITECTURE.md#administrative-responsibilities). The table below covers access within a tenant workspace.

| Level | Key | Checks |
| --- | --- | --- |
| Business domain account | Never-reused `iam_user.id` | The account is active, the credential is valid, and the session version is current. |
| Tenant member | `tenant_member.id`, unique per account and tenant | The account and tenant share a namespace, membership is active and grants apply only in that tenant. |

Organizations manage only their own accounts. A teacher account created by one school cannot accept another school’s invitation. A domain-owned account can belong to both schools. Suspending its membership at one school leaves the other membership intact. Disabling the account at domain level blocks access to both. See [Tenants and authorization](AUTHORIZATION.md) for invitations and administrative recovery.

Console hostnames select entries. Each business entry resolves to one namespace in one domain. Scope queries, writes, and cache keys by both tenant and business domain. When the context changes, recalculate permissions and rotate the session. Reject writes from pages that still use the old context. Global administrators do not inherit tenant permissions.

## Sign-out and membership

Signing out ends only the current session. Switching workspaces preserves membership. Leaving a tenant revokes the membership and its permissions without affecting other tenants.

## Design constraints for account deletion

- Before deletion, reauthenticate the user with an existing credential for the current account. Show the affected tenants, entitlements, and handover tasks within this domain. Tenant administrators cannot delete an account on someone else’s behalf. The deletion process must neither search for nor act on accounts in other domains.
- Provide a separate channel for personal information rights requests from people who cannot sign in. Accepting a request grants no sign-in access and transfers no existing entitlements.

Once the user confirms deletion, the account must move from `ACTIVE` to `CLOSING`. Immediately block sign-in and revoke all sessions and credentials for that account.

### Data cleanup and recovery requirements

Register cleanup tasks for each affected service in the same transaction. Use the request ID and business scope as the idempotency key for each task.

Cleanup covers account bindings, memberships, plugin data, caches, indexes, third-party processors, and backup restoration procedures. Assign responsibility even for plugins that are not loaded. Retry failed tasks and raise alerts. Report completion only after every task has finished or a lawful exception restricting further processing has been recorded for each outstanding item. Then move the account to `CLOSED` and issue a receipt. A new registration receives a new ID and restores neither membership nor data.

This preliminary design for mainland China draws on [Articles 23 and 24 of the Regulations on Network Data Security Management](https://app.www.gov.cn/govdata/gov/202409/30/520076/article.html) and [Article 47 of the Personal Information Protection Law](https://www.samr.gov.cn/zw/zfxxgk/fdzdgknr/bgt/art/2023/art_f374e8245320413181742e6d1baf4366.html). Make account deletion easy to request and delete or anonymize personal information afterward. If a statutory retention period has not expired or deletion or anonymization is technically difficult, limit processing to storage and necessary security measures. For each service, record the data categories, legal basis, retention period, responsible party, and cleanup procedure at expiry. Marking an account `CLOSED` alone does not complete cleanup.

## Design acceptance scenarios

- A `BIZ_ADMIN` can create the first tenant in an empty domain but cannot manage tenants in other domains or read tenant orders solely by virtue of that role. Reject tenant management API calls from users who hold only `GLOBAL_ADMIN`.
- Two accounts can store the same phone number at the same time. When a carrier reassigns a number, its new holder can register without asking for the number to be released.
- After a tenant switch, membership permission revocation, or account deletion, the old context can no longer access restricted resources.
- Deleting an account in domain A leaves domain B unaffected. Verify that retries after plugin downtime, duplicate deliveries, backup restoration, and re-registration never restore old permissions.

## Scope of personal identity verification

If the platform needs to identify individuals, review that capability separately. Define the evidence required, the scope of authorization, and procedures for account conflicts, lost credentials, appeals, corrections, data retention, and deletion. Specify how to undo an incorrect link and restore entitlements. The current sign-in and authorization flows assume none of these capabilities.

## Admin sessions and entry changes

The console uses a bearer token to access a server-side session in Redis. Each protected request checks the current entry, account status, session version and administrative grants. Removing a grant preserves access to the account profile. When no menu is available, domain-owned accounts land on **My workspaces** and other accounts land on their profile. See [Workspaces and endpoints](AUTHORIZATION.md#workspaces-and-endpoints).

Forms use `version` to detect conflicting edits. The server maintains a separate `session_version` for each scope. At sign-in it records the account and domain session versions. A mismatch in either invalidates the login. Clients never send these counters.

Suspending a domain increments its edit and session versions without updating individual accounts. Disabling an account increments both of its versions. Re-enabling it increments only its edit version. Revoking sessions alone leaves pending edits valid.

Disabling a domain revokes account sessions in all its namespaces. Reactivation requires fresh sign-in even if no request arrived during suspension. Renaming a host changes only the address requests must match. Disabling an account or changing its password revokes prior sessions by incrementing its session version.

Sessions depend on a valid identity and entry. Reactivation cannot revive revoked sessions. Removing an administrative role changes authorization on subsequent requests while preserving a valid login.
