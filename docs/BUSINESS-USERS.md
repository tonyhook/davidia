# Authorization design for business users

[简体中文](BUSINESS-USERS.zh.md)

This design defines optional authorization hosting for plugins. Existing [tenant authorization](AUTHORIZATION.md) governs the admin app. Business users here are consumers of a mini program, website or client. They have a separate authorization model from business-domain administrators.

## 11 rules for business user authorization

1. **Creation and editing.** The plugin creates users and edits ordinary attributes without notifying Core.
2. **Permanent deletion.** The plugin explicitly notifies Core. Core removes the user's direct grants, role assignments and group memberships in that tenant while preserving roles and groups.
3. **Suspension and reactivation.** The plugin explicitly notifies Core of both changes. Core preserves grants during suspension and reevaluates them under current rules on reactivation.
4. **Individual grants.** Open a user row to change that user's groups, roles and direct permissions. Core loads only that user's grants and the available groups, roles and permissions.
5. **Roles and groups.** Core manages roles and groups. Plugins declare a static permission catalog at registration. Core filters assignable permissions by the tenant's packages.
6. **Runtime checks.** The plugin maps attributes such as phone numbers to a single user ID within its domain. Core resolves permissions in the current tenant by that ID alone without querying the plugin directory.
7. **User list.** The plugin supports paging, sorting and search across all displayed fields. It supplies user IDs, enabled status, display names and supporting details. Core renders the list and actions. Display data plays no part in authorization.
8. **Identifier lifecycle.** The plugin supplies a stable, non-reusable ID unique within the declared identity scope. Name and phone changes preserve grants.
9. **On-demand records.** Core requires no initial user synchronization. It creates a record on the first direct grant, role assignment, group membership or suspension. Without a record the permission set is empty.
10. **Reliable notifications.** Deletion, suspension and reactivation notifications must be idempotent. The plugin retries failures and prevents stale notices from overriding newer state. It immediately blocks restricted operations on suspension or deletion.
11. **Group membership.** The group page manages only the group name, roles and direct permissions. Add or remove members only through the individual user's grants.

## Administration

In the tenant workspace, show tenant administration, business user administration and plugin pages in that order. Evaluate visibility independently and hide empty sections. An operator can access all permitted pages without switching accounts or workspaces.

| Business user administration | Operations |
| --- | --- |
| Business users | Open grants from a single row to manage that user's groups, roles and direct permissions. Registered plugin dialogs handle creation, editing and deletion |
| Business roles | Core manages role names and assignable permissions |
| Business groups | Core manages only group names, roles and direct permissions |

Core refreshes the current list when a plugin dialog closes. User details show effective permissions and their sources. An optional read-only overview can summarize users and grant sources by permission. All changes take place on the user, role and group pages.

Tenant membership governs access to the admin app. Business users access consumer services. Both interfaces can share form and list components while keeping reads, writes and authorization checks separate. A business user identity cannot accept admin invitations, acquire management roles or sign in to the admin app. A person using both surfaces must independently satisfy each surface's authentication and authorization rules.

## Management authority

Only an active `TENANT_ADMIN` in the current tenant may access these pages, including any optional read-only view. The server verifies the current workspace, active membership and tenant administrator status on every read and write. Revocation prevents further reads and changes from an open page.

Business user administration is excluded from permission catalogs, packages, roles and groups. Packages limit the permissions available for assignment to business users. Business users, groups and roles cannot reference another tenant, another plugin or admin objects. Existing [Core rules](AUTHORIZATION.md) govern granting, inviting, removing and restoring tenant administrators.

## Identity and data ownership

The plugin authenticates credentials, maintains sessions, supports directory searches and supplies stable, non-reusable subject identifiers. Core derives ownership from the verified business domain, plugin and tenant context. It stores authorization relationships and leaves consumer credentials with the plugin. The existing `PluginAccess.BusinessUser` represents an admin account in a business domain and cannot identify consumers. See [client entry points](CLIENTS.md).

- Domain identities are unique within a business domain and plugin. Tenants independently admit and authorize each identity. A tenant cannot enumerate the domain directory or modify shared credentials.
- Tenant identities are unique within a tenant. Equal identifiers, names or phone numbers do not associate identities across tenants.
- The plugin declares the identity scope. Core identifies a subject by business domain, plugin, scope, owner ID and plugin subject key. A grant target combines the subject with the current tenant. Roles, groups and grants belong to that tenant. A subject can be registered before signing in and receives no implicit privileges.
- Directory searches return only manageable subjects in this tenant. The plugin verifies existence and ownership. Browser-supplied identifiers cannot authenticate a subject. Cross-database references use stable keys without foreign keys. Directory outages block new bindings and grants without marking users as deleted.
- The plugin owns identity status. Core can suspend a tenant's access while retaining grants. Retired identifiers cannot be reused. Preserve historical identifiers and necessary snapshots in audit records. Version checks prevent concurrent edits from silently overwriting changes.

### Phone numbers

The plugin determines whether a phone number is a sign-in credential, an identity lookup key or a contact attribute. Users who lose access to a phone credential may need an administrator in the owning scope to verify their identity and rebind it through the plugin. Editing an ordinary contact number leaves sign-in and permissions unchanged. Core uses the stable subject identifier and never infers a change of person or transfers grants from a phone number change.

Display details help administrators identify, find and distinguish people. A phone number may describe an employee identified by staff ID and independently serve as an identifier in another matching rule. Core never uses these values for identity matching or grant calculation.

After WeChat authentication, Eggplant matches the authorized phone number to a person. Each plugin resolves conflicts between identifiers and chooses one identity for the operation. A lookup accepts one stable subject key. Core combines grant sources only within that identity.

## Permission resolution

Plugins explicitly declare flat consumer permission catalogs. Admin and consumer grants occupy separate spaces. Packages distinguish the two and existing admin packages do not enable consumer permissions implicitly. Roles do not inherit and groups do not nest.

Admin members and consumers may have identically named actions. For the relative key `record:read` in plugin `example`, admin members use `example:record:read` and consumers use `example:consumer:record:read`. Packages store these keys separately. Neither key grants the other.

```text
sources = direct user grants ∪ user roles ∪ direct group grants ∪ group roles
effective = sources ∩ plugin consumer catalog ∩ union of tenant consumer packages
```

Validate the identity, tenant and association before resolving permissions. Removing one source leaves others intact. Removing a package or declaration makes retained grants ineffective. When restoring availability, show which grants would resume. Changes, suspensions and revocations take effect on the next protected request. A login-time snapshot cannot authorize later operations.

Consumer requests first pass deployment and tenant coverage checks. The plugin resolves the current subject from its authenticated session and asks Core for permissions through a capability bound to that plugin. Anonymous endpoints can retain their existing deployment checks. Operations depending on hosted authorization fail closed if it is unavailable. Core evaluates action permissions. The plugin checks target resources, data scope and conflicts of interest.

## School example

A school retains a stable person ID. The mini program matches the current WeChat-authorized phone number to an enabled profile on each request. When an administrator changes a number, the old number loses access to the profile and the new number matches the existing grants. Phone matching alone cannot detect a recycled number before the directory is updated. Warn operators of this risk. Admin and consumer identifiers are not interchangeable.

School and sports management can replace two profile flags with independent consumer permissions. Sports management alone grants no review rights. School managers have school-wide review rights and volunteers review within explicit scopes. Both must recuse themselves from their own families. School-wide review alone does not permit publishing collective media. Running club management also checks parent status and phone number. A person with no hosted grants may still have plugin review scopes. Distinguish that case from suspension or an authorization outage.

## Acceptance criteria

1. Active tenant administrators can manage business users, roles and groups. Ordinary members cannot access them even with all plugin permissions. The next request after losing administrator status is denied.
2. One domain identity can have independent permissions in two tenants. Equal tenant-local identifiers remain isolated. Invalid tenant, subject, group or role references cause no writes.
3. Grant one permission through all four paths. Revoke each source from the user, role or group page. User details show remaining sources. After the final revocation the next operation in the existing session is denied.
4. Package removal, suspension, loss of deployment coverage or identity resolution failure prevents affected operations from existing pages and sessions.
5. Group pages cannot edit membership. Editing one user's grants loads no other users and changes only that user's memberships.
6. Phone changes preserve grants. Suspension blocks access and reactivation respects current packages. Repeated deletion notices leave other users, roles and groups intact.
7. Plugins that opt out have no additional menu section. Existing admin access, anonymous APIs and consumer sign-in remain unchanged.
