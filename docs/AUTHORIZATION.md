# Tenants and authorization

[简体中文](AUTHORIZATION.zh.md)

[Authorization design for business users](BUSINESS-USERS.md)

## Tenants and members

A tenant operates independently. Two schools can share a sign-in page while managing their own members, roles and running records. A teacher who works at both schools can use a grant from one school only at that school.

| Object | Ownership and constraints |
| --- | --- |
| Tenant | Belongs to one namespace, which determines the business domain |
| Membership | Links an account and a tenant in the same namespace. Each pair has at most one membership |
| Group | Within one domain or tenant. Accounts or members can join several groups. Groups cannot nest |
| Business role | Shares a scope with its recipients. Roles cannot inherit other roles |
| Package | Managed by a domain. Contains only tenant operations and may cover several tenants in that domain |

Account ownership determines who manages credentials. Membership determines which workspaces an account can enter. See [account boundaries](IDENTITY.md#account-boundaries) for ownership and membership restrictions.

## Administrative authority

| Administrative role | Recipient | Responsibilities |
| --- | --- | --- |
| `GLOBAL_ADMIN` | Core account | Manage domains and appoint the first domain administrator during provisioning |
| `BIZ_ADMIN` | Domain-owned account in the primary namespace | Manage tenants, domain-owned accounts, packages and package assignments in the domain |
| `TENANT_ADMIN` | Tenant member | Manage tenant-owned accounts, members, groups, business roles and grants. Inspect the tenant’s entitlements |

Administrative roles have separate grants. Groups can receive only business roles. Domain administrators use the primary entry to list, edit, enable and disable tenants across the domain’s namespaces. Creating the first tenant requires no membership. A tenant administrator can manage the tenant without a package and can explicitly assign business roles to themselves.

### Tenant provisioning

The domain administrator selects a namespace in the domain. For the first administrator, they create a tenant-owned account or select an active domain-owned account in that namespace. Tenant creation, account provisioning, membership and the `TENANT_ADMIN` grant share one transaction. A username conflict or failed grant rolls back the entire operation. A new tenant starts without packages. The first administrator starts without business roles.

### Admission

Creating a tenant-owned account also creates its membership. Domain-owned accounts must accept an invitation to join an existing tenant, even with `BIZ_ADMIN`. Memberships and grants are independent across tenants.

### Member invitations

Any active member may issue an invitation. Members may select roles they hold in the tenant. Tenant administrators may grant any tenant role, including `TENANT_ADMIN`. A manager with both operator and manager roles can invite a colleague as an operator. Subsequent changes to either member’s roles are independent.

The issuer selects roles and decides whether approval is required, then shares a link or QR code. The link carries only a random token. The server stores the tenant, issuer, roles, approval requirement and expiry. Plugins manage their own consumer registration, referrals and bulk invitations.

Only active domain-owned accounts in the same namespace can accept. An existing membership cannot be duplicated or reactivated this way. Opening the link and signing in do not consume it. The tenant must be active and the invitation unexpired. Only the first eligible account to confirm can claim it, even under concurrent requests.

- Without approval, the tenant commits to the grant at issuance. The issuer leaving, being suspended or changing roles does not affect it. Acceptance, membership and role grants share one transaction.
- With approval, confirmation reserves the invitation for the recipient. Approval creates the membership and grants the preset roles in one transaction.

Open **Member invitations** in the tenant and copy the link or show its QR code. The link is shown only at creation. The server stores a digest of the token. Invitations expire seven days after issuance, including those awaiting approval. Rejection consumes the link.

#### Approval handoff

The issuer must remain an active member able to grant every preset role. For ordinary members, both direct and group grants count. If an editor and proofreader invites a colleague as an editor, losing the proofreader role does not affect approval.

| When the issuer loses eligibility | Eligible reviewers | If the issuer regains eligibility |
| --- | --- | --- |
| Already ineligible when the recipient confirms | Any active administrator of this tenant | Review stays with the administrators |
| After confirmation, while awaiting approval | Any active administrator of this tenant takes over temporarily | Pending decisions return to the issuer |

Approval rechecks recipient eligibility. Deleting a preset role invalidates outstanding invitations. Editing its permissions leaves the reviewer unchanged. The new member receives the role with its current permissions. Joining a tenant preserves the current workspace.

### Recovery of administrative authority

After provisioning, tenant administrators manage their own administrative grants. Local changes must preserve at least one effective administrator, even during concurrent revocations. Eligibility depends on the account, membership and administrative grant. Suspending the tenant, withdrawing a package or forgetting a password has no effect on that eligibility.

A domain can disable its own accounts. If this leaves a tenant without an effective administrator, the direct domain administrator can appoint one using the same eligibility rules as at provisioning. Serialize this check and appointment with changes to administrative grants in the tenant. Reject the appointment if any effective administrator remains. Recovery gives domain administrators no authority to replace an incumbent or directly assign business roles.

Tenant administrators can grant or revoke administrative authority and suspend or restore membership separately in **Members**. Suspension preserves grants. Revoking administrative authority leaves business roles unchanged.

The domain tenant list shows the number of effective administrators. When it reaches zero, a domain administrator can recover an enabled tenant by creating an account or selecting a domain-owned account at that entry. Recovery reuses active memberships and cannot reactivate a suspended member.

## Business permissions

Domain and tenant roles follow the same rules. A domain combines roles assigned to its own account directly and through groups, then keeps only domain operations registered by its plugin. A support agent may handle domain tickets without access to tenant records. Domain permissions stay outside tenant packages and role editors.

### Managing packages

In **Packages**, domain administrators select permissions and recipient tenants. To withdraw a package, deselect the tenant and save. In the tenant workspace, administrators can search **Available permissions** by name or qualified key.

Packages list plugin permissions separately for admin members and business users. Administrators can select `example:record:read` and `example:consumer:record:read` independently. Packages store the full keys. Admin role editors and effective member grants use only the admin member catalog. Domain permissions stay outside packages.

The name, permissions and recipients share one edit version. A stale version or a tenant from another domain rejects the entire edit. Removing a recipient withdraws only that package. The tenant can use the union of its packages filtered by the plugin’s current tenant permissions. This set limits what roles can grant. Members still need a role grant.

### Tenant permissions

The plugin declares operations. The domain decides which operations a tenant can use. The tenant decides which members can perform them. Each domain identifies exactly one plugin. When creating packages or adding permissions to roles, the server rejects permissions from other plugins. A tenant may add only permissions covered by its current packages to a role.

A package can be granted only within its domain. Every link between a role, a member and a group must stay within one tenant. Even tenants using the same plugin cannot reference each other’s roles or groups.

A tenant can receive several packages. A member can receive several business roles directly and through multiple groups. For each operation the server computes the following intersection.

```text
Effective permissions = permissions registered by the current domain’s plugin
                      ∩ union of permissions in the tenant’s packages
                      ∩ union of permissions from direct and group role grants
```

An active member may have no business permissions. Grants within each layer combine by union, with no explicit deny rules. Revoking a grant removes only that source. Deleting a group removes its membership and role links and preserves the members and roles themselves.

### Roles and groups

Domain administrators manage roles and groups in their domain. Tenant administrators manage them in the selected tenant. Role names and group names are each unique within their scope. Different scopes may reuse a name. Administrative authority requires a separate grant regardless of the name.

Roles store qualified permission keys. Domain roles can add only the plugin’s domain permissions. Tenant roles can add only tenant permissions covered by current packages. When a package is withdrawn or the plugin drops a permission, the editor marks the existing key unavailable. Administrators may retain or remove it. Once removed, the key must be available again before it can be added.

Groups contain people directly. Domain groups select domain-owned accounts, with the entry host distinguishing duplicate usernames. Tenant groups select members of that tenant. Suspended people retain existing group memberships but cannot join new groups. Deleting a group preserves accounts and tenant memberships.

Each role or group has a single edit version covering its name and list. Saving and deleting both check this version. An edit from an earlier workspace cannot take effect in the new workspace.

From the role list, choose **Assign role** to select people and groups separately. Saving replaces both lists and checks the same version as edits to the role’s permissions. Suspended people may retain or lose existing grants but cannot receive new ones. Group membership does not select a person in the direct list. Removing a direct grant leaves group grants intact.

### Grant and revocation example

Example declares `record:read`, which the platform registers as `example:record:read`. A school receives a basic package with this permission. Its administrator creates a Records Reader role and assigns it to the school office group and directly to Lin, a member of that group.

| Change | Lin’s read access to records | Reason |
| --- | --- | --- |
| Revoke Lin’s direct role | Granted | The group still grants it |
| Withdraw the only package covering this permission | Denied | The role retains the permission but the tenant loses access |
| Grant the package again | Granted | The existing group grant applies again |
| Remove Lin from the group | Denied | No remaining role grants the permission |

Domain administrators grant and revoke packages manually. Package edits and revocations take effect on the next authorization check. Tenant administrators can inspect and remove inactive permissions from roles. Restoring a package cannot recreate a deleted grant. Disabling an account, membership or tenant preserves grants. Recalculate effective permissions on reactivation.

## Workspaces and endpoints

A workspace is the operating scope of a session. The header switches tenants directly. Domain administration rights are suspended inside a tenant. Tenant-owned accounts have a fixed tenant.

The header shows a workspace menu for domain-owned accounts with at least two choices. Each available tenant counts as one workspace. Business operations counts as another for domain administrators. With one workspace, the header shows only its name. Open **My workspaces** from the menu or reload the page to pick up new memberships. Refresh an empty list or choose a tenant if none is selected. Opening the list preserves the selection. Leaving the current tenant clears the selection without signing out or ending membership. Domain administrators at the primary entry can switch to business operations at the top of the list. Tenant-owned accounts stay in their tenant without a workspace switcher.

In the tenant menu, open **Member invitations** to see invitations you sent and decisions awaiting your review. Switching workspaces reloads data in the new scope.

After sign-in, accounts can reach their profile, authorized administration areas and tenant workspaces they belong to. Switching tenants verifies membership, rotates the session and recalculates permissions. The client refreshes menus and discards late responses from the previous workspace. The tenant in a request must match the current workspace. Writes from stale pages must never affect the new tenant.

After sign-in, restoration or a workspace switch, the console uses the final session to load effective permissions for the current domain or tenant. The plugin slug, tenant ID, current audiences and permission keys form a read-only client access context. Tenant administrators are also tenant members. Domain administrator status applies only in the domain workspace. Menu visibility and route admission use the same context. Recheck permissions on entry to protected pages. Clear and reload permissions after grant changes. If loading fails, deny pages requiring a permission while keeping audience-only pages available.

Plugins may explicitly bind verified external credentials to existing accounts under their own policies. The platform evaluates grants for the account in its current workspace. Explicitly public endpoints may skip membership and role queries. Tenant data still requires a tenant scope.

On entry the server records the IDs and session versions of the tenant and membership. A writer disabling either must increment its `session_version` in the same transaction. Checking the enabled flag alone misses suspension and reactivation between requests. Renames and role changes preserve session versions.

Suspending a tenant or membership invalidates the selected workspace. The personal account remains available. When restoring the workspace list, the server clears a stale selection and rotates the token. Re-entry requires fresh membership checks even for the same tenant. Discard previous grants, data scopes and pending results. Changes to roles, groups or packages apply on subsequent requests without ending the login.

| Requirement | Server checks |
| --- | --- |
| Domain permission | Require the domain workspace and a domain-owned account with the specified domain permission for this plugin |
| Active membership | Validate the current entry, account, domain plugin, tenant and membership. Match the target tenant to the session |
| Tenant permission | Check membership and require the specified permission from the current plugin in the effective set |
| Tenant administration | Check membership and require `TENANT_ADMIN` in this tenant |

Membership-only operations can skip package, group and business role queries. A plugin can declare no business permissions at all. Console menus and pages use the same permission keys. The server checks each request independently, including direct URLs and requests from pages opened before revocation.

The platform supplies verified domain and tenant IDs to the plugin. The plugin scopes reads, writes and cache access to those IDs, including lookups by record ID. The plugin decides which individual records members can access. For example, a school running plugin can restrict teachers to records from the classes they teach. It maintains class assignments separately from groups used for bulk authorization.

Plugins can use a shared library for inherited access rules while owning resource relationships, grants and migrations. A private diary needs only tenant and author filters, with no custom roles.
