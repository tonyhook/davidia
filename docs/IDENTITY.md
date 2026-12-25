# Business domain accounts and account deletion

At this stage, the platform verifies that a user can authenticate with an existing credential. It does not try to determine whether two accounts belong to the same person. The sections below describe the intended design for regular accounts. The account table currently stores no phone numbers.

## Account boundaries

- Each regular account belongs to one business domain (Biz). Account IDs are never reused. Global administrators sign in separately and receive no tenant permissions by default.
- Username and password authentication is scoped to the entry namespace. Names can repeat across namespaces. Optional contact numbers confer no permissions.

## Plugin consumer sessions

Plugins own consumer records, cross-client linking, resource access, bans and appeals. Consumers need no console account or membership. Davidia keeps no consumer directory and never links users automatically by phone or UnionID.

Anonymous requests create no sessions. After verifying an identity a plugin can issue a Redis session. Its bearer credential is valid only for the issuing plugin, application and client. Public endpoints accept optional credentials. Protected endpoints require them. Invalid or out-of-scope credentials on either return 401. Signing out revokes the current session.

| Session data | Scope | Purpose |
| --- | --- | --- |
| identifier | Plugin and client | Required native identifier such as a verified OpenID |
| subject | Plugin and application | Optional plugin-defined or computed key for cross-client revocation |
| payload | One session | Optional opaque data interpreted only by the plugin |

Mappings expire with sessions. To ban a parent, a school running plugin first blocks new sign-ins and then revokes every session for that subject across clients. The plugin coordinates concurrent bans and sign-ins and checks family relationships and video visibility.

## Access control

Deployment initializes the Core `GLOBAL_ADMIN`. A single transaction creates a business domain, its primary username namespace, its entry, its initial local account, and its `BIZ_ADMIN` grant. Tenant provisioning creates an account or selects an active Biz-owned account in the selected namespace, adds the first member and grants `TENANT_ADMIN` in one transaction. Each scope can check its own grants without knowing who provisioned it.

Only Biz-owned accounts in the primary namespace can receive `BIZ_ADMIN`. Administrators manage the entire Biz from its primary entry. This role grants neither sign-in at other entries nor tenant membership.

### Console account administration

Changing your own password requires no role or membership. Disabling membership revokes access only to that tenant.

Username, namespace and ownership are fixed at creation. Without a tenant owner, the namespace determines Core or Biz ownership. Tenant accounts join their owner automatically and can belong only to that tenant. Only Biz-owned accounts can join multiple tenants in one namespace. Derive external status from ownership. Never list other workspaces on a membership. External members accept expiring single-use invitations without implicit roles. Links expire after 24 hours. Store only a token digest. Recheck the issuer’s authority at redemption and reject existing memberships, including suspended ones.

Administrators are peers. Organizations manage their own accounts. A parent can reset passwords only for administrators owned by its direct child. Users supply the current password to change it. Administrators choose reset passwords. No mandatory first-login change applies. Password changes, resets and account suspension invalidate previous sessions permanently. Suspension preserves grants. Restoring an account or membership reactivates remaining grants. There is no deletion.

Local actions must preserve a last active administrator even when a tenant is suspended. Disabling a Biz-owned account can leave a tenant without administrators. Only then may the Biz appoint a replacement under the provisioning rules. Core recovery uses a local server command.

Run `java -jar davidia.jar reset-admin-password --username admin` as the service user with the same working directory and database configuration. Substitute the actual username. Enter the new password twice at the terminal (12 to 128 characters). This command resets an existing Core administrator password and invalidates old sessions. It preserves account status and grants, starts no web server and runs no migrations.


An account may hold zero, one, or several roles. The entry point determines the username namespace. Each grant applies only within its assigned scope. Creating a child scope grants no access to it. For example, Core and a soundtrack business can each have an `admin` account with independent credentials and grants.

The `BIZ_ADMIN` for each domain manages [domain operations](ARCHITECTURE.md#35-admin-entry-points-and-sessions-spring-session). The table below covers access within a tenant workspace.

| Level | Key | Checks |
| --- | --- | --- |
| Business domain account | Never-reused `iam_user.id` | The account is active, the credential is valid, and the session version is current. |
| Admin console membership | `tenant_member.id`, unique per tenant and account | The account and tenant share a namespace and the membership is active. Direct and group roles are scoped to that tenant. |
| Business resource | Tenant, business domain, resource ID | A granted package includes the required permission, the action is authorized, and the record falls within the data scope for that action. |

Console hostnames select entries. Each business entry resolves to one namespace in one domain. Scope queries, writes, and cache keys by both tenant and business domain. When the context changes, recalculate permissions and rotate the session. Reject writes from pages that still use the old context. Global administrators do not inherit tenant permissions.

## Signing out, leaving a tenant, and deleting an account

- Signing out ends only the current session. Leaving a tenant revokes the membership and its permissions without affecting other tenants.
- Before deletion, reauthenticate the user with an existing credential for the current account. Show the affected tenants, entitlements, and handover tasks within this domain. Tenant administrators cannot delete an account on someone else’s behalf. The deletion process must neither search for nor act on accounts in other domains.
- Provide a separate channel for personal information rights requests from people who cannot sign in. Accepting a request grants no sign-in access and transfers no existing entitlements.

Once the user confirms deletion, the account moves from `ACTIVE` to `CLOSING`. Immediately block sign-in and revoke all sessions and credentials for that account. Register cleanup tasks for each affected service in the same transaction. Use the request ID and business scope as the idempotency key for each task.

Cleanup covers account bindings, memberships, plugin data, caches, indexes, third-party processors, and backup restoration procedures. Assign responsibility even for plugins that are not loaded. Retry failed tasks and raise alerts. Report completion only after every task has finished or a lawful exception restricting further processing has been recorded for each outstanding item. Then move the account to `CLOSED` and issue a receipt. A new registration receives a new ID and restores neither membership nor data.

This preliminary design for mainland China draws on [Articles 23 and 24 of the Regulations on Network Data Security Management](https://app.www.gov.cn/govdata/gov/202409/30/520076/article.html) and [Article 47 of the Personal Information Protection Law](https://www.samr.gov.cn/zw/zfxxgk/fdzdgknr/bgt/art/2023/art_f374e8245320413181742e6d1baf4366.html). Make account deletion easy to request and delete or anonymize personal information afterward. If a statutory retention period has not expired or deletion or anonymization is technically difficult, limit processing to storage and necessary security measures. For each service, record the data categories, legal basis, retention period, responsible party, and cleanup procedure at expiry. Marking an account `CLOSED` alone does not complete cleanup.

## Acceptance scenarios

- A `BIZ_ADMIN` can create the first tenant in an empty domain but cannot manage tenants in other domains or read tenant orders solely by virtue of that role. Reject tenant management API calls from users who hold only `GLOBAL_ADMIN`.
- Two accounts can store the same phone number at the same time. When a carrier reassigns a number, its new holder can register without asking for the number to be released.
- After a tenant switch, membership permission revocation, or account deletion, the old context can no longer access restricted resources.
- Deleting an account in domain A leaves domain B unaffected. Verify that retries after plugin downtime, duplicate deliveries, backup restoration, and re-registration never restore old permissions.

## Future identity verification

If the platform needs to identify individuals, review that capability separately. Define the evidence required, the scope of authorization, and procedures for account conflicts, lost credentials, appeals, corrections, data retention, and deletion. Specify how to undo an incorrect link and restore entitlements. The current sign-in and authorization flows assume none of these capabilities.
