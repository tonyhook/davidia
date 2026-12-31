package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.auth.EntryAccess;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import cc.tonyhook.davidia.core.tenant.AccessManagement.EditGrants;
import cc.tonyhook.davidia.core.tenant.AccessManagement.EditGroup;
import cc.tonyhook.davidia.core.tenant.AccessManagement.EditRole;
import cc.tonyhook.davidia.core.tenant.BusinessAccounts.ChangeAccountStatus;
import cc.tonyhook.davidia.core.tenant.TenantPackages.EditPackage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

class AccessManagementTest {
    private record Plugin(PluginDescriptor descriptor,
            List<Permission> permissions) implements BusinessPlugin {
    }

    private static final String CONSUMER_READ = "alpha:consumer:record:read";
    private static final String READ = "alpha:record:read";
    private static final String REPORT = "alpha:report:read";
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final BusinessFixtures accounts = new BusinessFixtures();
    private AccessController api;
    private TenantRepository tenants;
    private TenantPackages packages;
    private Workspaces.Scope scope;
    private long school;
    private long other;
    private long user;
    private long outsider;
    private JdbcClient jdbc;
    private Permission read;
    private Permission report;
    private Plugin plugin;

    @BeforeEach
    void setup() {
        read = new Permission(
                Permission.Scope.TENANT,
                "record:read",
                "Read records",
                "查看记录");
        report = new Permission(
                Permission.Scope.BUSINESS,
                "report:read",
                "Read reports",
                "查看报表");
        var consumerRead = new Permission(
                Permission.Scope.CONSUMER,
                "record:read",
                "Read records",
                "查看记录");
        plugin = new Plugin(
                new PluginDescriptor("alpha", "Alpha", "1"),
                List.of(read, report, consumerRead));

        accounts.register(context);
        context.registerBean(PluginRegistry.class, () -> new PluginRegistry(List.of(plugin)));
        context.register(TenantManagementTest.Security.class,
                TenantRepository.class,
                MemberRepository.class,
                TenantPackages.class,
                BusinessAccounts.class,
                Workspaces.class,
                AccessRepository.class,
                AccessManagement.class,
                AccessController.class);
        context.refresh();

        jdbc = context.getBean(JdbcClient.class);
        api = context.getBean(AccessController.class);
        tenants = context.getBean(TenantRepository.class);
        packages = context.getBean(TenantPackages.class);
        long ns = accounts.seedBusiness(1, "alpha", "business-test");
        long beta = accounts.seedBusiness(2, "beta", "business-test");
        school = tenants.insert(ns, "School");
        other = tenants.insert(ns, "Other");
        user = tenants.candidates(1, ns).getFirst().id();
        outsider = tenants.candidates(2, beta).getFirst().id();

        long member = tenants.insertMember(ns, school, user);
        tenants.grantRole(member, TenantPlatformRole.TENANT_ADMIN);
        tenants.insertMember(ns, other, user);
        scope = context.getBean(Workspaces.class).requireScope(user, school);
        SecurityContextHolder.getContext().setAuthentication(accounts.login("alpha.localhost"));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void tenantRolesCannotGrantConsumerPermissionsFromTheSamePackage() {
        packages.create(1,
                new EditPackage("Both", Set.of(READ, CONSUMER_READ), Set.of(school), null));
        assertEquals(Set.of(READ), api.roles(school, scope, 1L, user).permissions().keySet());
        assertThrows(InvalidInputException.class,
                () -> api.createRole(school,
                        scope,
                        1L,
                        user,
                        new EditRole("Consumer", Set.of(CONSUMER_READ), null)));
        assertTrue(api.roles(school, scope, 1L, user).roles().isEmpty());
    }

    @Test
    void matchingOwnerIdsDoNotShareNamesPermissionsOrEditAuthority() {
        assertEquals(1L, school);
        api.createRole(null, null, 1L, user, new EditRole("Operator", Set.of(REPORT), null));
        var domain = api.roles(null, null, 1L, user);
        assertEquals(Set.of(REPORT), domain.permissions().keySet());
        var role = domain.roles().getFirst();

        assertThrows(InvalidInputException.class,
                () -> api.createRole(null,
                        null,
                        1L,
                        user,
                        new EditRole("Reader", Set.of(READ), null)));
        assertThrows(InvalidInputException.class,
                () -> api.createRole(school,
                        scope,
                        1L,
                        user,
                        new EditRole("Operator", Set.of(REPORT), null)));
        api.createRole(school, scope, 1L, user, new EditRole("Operator", Set.of(), null));
        assertTrue(api.roles(school, scope, 1L, user).roles().getFirst().items().isEmpty());
        assertThrows(StaleVersionException.class,
                () -> api.deleteRole(school, scope, 1L, user, role.id(), 0));
        assertEquals(domain, api.roles(null, null, 1L, user));
    }

    @Test
    void inactivePermissionsCanBeRetainedOrRemovedButNotAddedBack() {
        var plan = packages.create(1,
                new EditPackage("Basic", Set.of(READ), Set.of(school), null));
        api.createRole(school, scope, 1L, user, new EditRole("Reader", Set.of(READ), null));
        long id = api.roles(school, scope, 1L, user).roles().getFirst().id();

        packages.update(1,
                plan.id(),
                new EditPackage("Basic", Set.of(READ), Set.of(), 0L));
        var inactive = api.roles(school, scope, 1L, user);
        assertTrue(inactive.permissions().isEmpty());
        assertEquals(Set.of(READ), inactive.roles().getFirst().items());

        api.updateRole(school, scope, 1L, user, id, new EditRole("Staff", Set.of(READ), 0L));
        api.updateRole(school, scope, 1L, user, id, new EditRole("Staff", Set.of(), 1L));
        assertThrows(InvalidInputException.class,
                () -> api.updateRole(school,
                        scope,
                        1L,
                        user,
                        id,
                        new EditRole("Denied", Set.of(READ), 2L)));
        assertEquals("Staff", api.roles(school, scope, 1L, user).roles().getFirst().name());

        packages.update(1,
                plan.id(),
                new EditPackage("Basic", Set.of(READ), Set.of(school), 1L));
        assertTrue(api.roles(school, scope, 1L, user).roles().getFirst().items().isEmpty());
        api.updateRole(school, scope, 1L, user, id, new EditRole("Staff", Set.of(READ), 2L));
        api.deleteRole(school, scope, 1L, user, id, 3);
        assertTrue(api.roles(school, scope, 1L, user).roles().isEmpty());
    }

    @Test
    void groupMembershipIsLocalAndDeletingAGroupPreservesThePerson() {
        long member = scope.memberId();
        long foreign = jdbc.sql("SELECT id FROM tenant_member WHERE tenant_id = ?")
                .param(other)
                .query(Long.class)
                .single();
        assertThrows(InvalidInputException.class,
                () -> api.createGroup(null,
                        null,
                        1L,
                        user,
                        new EditGroup("Team", Set.of(outsider), null)));
        assertThrows(InvalidInputException.class,
                () -> api.createGroup(school,
                        scope,
                        1L,
                        user,
                        new EditGroup("Team", Set.of(foreign), null)));

        api.createGroup(null, null, 1L, user, new EditGroup("Team", Set.of(user), null));
        var edit = new EditGroup("Team", Set.of(member), null);
        api.createGroup(school, scope, 1L, user, edit);
        assertThrows(ResourceConflictException.class,
                () -> api.createGroup(school, scope, 1L, user, edit));
        var group = api.groups(school, scope, 1L, user).groups().getFirst();
        assertEquals(Set.of(member), group.items());

        api.updateGroup(school,
                scope,
                1L,
                user,
                group.id(),
                new EditGroup("Staff", Set.of(), 0L));
        assertThrows(StaleVersionException.class,
                () -> api.deleteGroup(school, scope, 1L, user, group.id(), 0));
        api.deleteGroup(school, scope, 1L, user, group.id(), 1);
        var after = api.groups(school, scope, 1L, user);
        assertTrue(after.groups().isEmpty());
        assertEquals(member, after.people().getFirst().id());
        assertEquals(1, api.groups(null, null, 1L, user).groups().size());
    }

    @Test
    void suspendedAccountsCanStayInExistingGroupsButCannotJoinNewOnes() {
        long namespace = tenants.findEntries(1).getFirst().namespaceId();
        var business = context.getBean(BusinessAccounts.class);
        business.create(1, namespace, new CreateAccount("staff", "business-test"));
        long staff = business.list(1).getFirst().id();
        var people = Set.of(staff);
        api.createGroup(null, null, 1L, user, new EditGroup("A", people, null));
        long group = api.groups(null, null, 1L, user).groups().getFirst().id();

        business.changeStatus(1, user, staff, new ChangeAccountStatus(false, 0L));
        api.updateGroup(null, null, 1L, user, group, new EditGroup("B", people, 0L));
        assertThrows(InvalidInputException.class,
                () -> api.createGroup(null, null, 1L, user, new EditGroup("C", people, null)));
        api.updateGroup(null, null, 1L, user, group, new EditGroup("B", Set.of(), 1L));
        assertThrows(InvalidInputException.class,
                () -> api.updateGroup(null,
                        null,
                        1L,
                        user,
                        group,
                        new EditGroup("B", people, 2L)));
        assertTrue(api.groups(null, null, 1L, user).groups().getFirst().items().isEmpty());
    }

    @Test
    void workspaceAndAdministratorMustStillMatch() {
        assertThrows(AccessDeniedException.class, () -> api.roles(null, scope, 1L, user));
        assertThrows(AccessDeniedException.class, () -> api.roles(school, null, 1L, user));
        assertThrows(AccessDeniedException.class, () -> api.roles(other, scope, 1L, user));
        assertThrows(AccessDeniedException.class, () -> api.groups(null, null, 2L, user));
        var ordinary = context.getBean(Workspaces.class).requireScope(user, other);
        assertThrows(AccessDeniedException.class, () -> api.groups(other, ordinary, 1L, user));

        tenants.update(1, school, "School", false, 0);
        tenants.update(1, school, "School", true, 1);
        assertThrows(AccessDeniedException.class,
                () -> api.createRole(school,
                        scope,
                        1L,
                        user,
                        new EditRole("Stale", Set.of(), null)));
        accounts.global();
        assertThrows(AccessDeniedException.class, () -> api.roles(null, null, 1L, user));
    }

    @Test
    void directAndGroupGrantsRemainIndependentOfPackagesAndAdministration() {
        var plan = packages.create(1,
                new EditPackage("Basic", Set.of(READ), Set.of(school), null));
        api.createRole(school, scope, 1L, user, new EditRole("Reader", Set.of(READ), null));
        api.createGroup(school,
                scope,
                1L,
                user,
                new EditGroup("Team", Set.of(scope.memberId()), null));
        long role = api.roles(school, scope, 1L, user).roles().getFirst().id();
        long group = api.groups(school, scope, 1L, user).groups().getFirst().id();
        assertTrue(api.permissions(school, scope, 1L, user).isEmpty());

        var both = new EditGrants(Set.of(scope.memberId()), Set.of(group), 0L);
        api.assign(school, scope, 1L, user, role, both);
        assertEquals(Set.of(READ), api.permissions(school, scope, 1L, user).keySet());
        assertThrows(StaleVersionException.class,
                () -> api.assign(school, scope, 1L, user, role, both));
        assertThrows(StaleVersionException.class,
                () -> api.deleteRole(school, scope, 1L, user, role, 0));

        api.assign(school, scope, 1L, user, role, new EditGrants(Set.of(), Set.of(group), 1L));
        assertTrue(api.grants(school, scope, 1L, user, role).directIds().isEmpty());
        assertEquals(Set.of(READ), api.permissions(school, scope, 1L, user).keySet());
        packages.update(1,
                plan.id(),
                new EditPackage("Basic", Set.of(READ), Set.of(), 0L));
        assertTrue(api.permissions(school, scope, 1L, user).isEmpty());
        packages.update(1,
                plan.id(),
                new EditPackage("Basic", Set.of(READ), Set.of(school), 1L));
        assertEquals(Set.of(READ), api.permissions(school, scope, 1L, user).keySet());

        api.deleteGroup(school, scope, 1L, user, group, 0);
        assertTrue(api.permissions(school, scope, 1L, user).isEmpty());
        assertTrue(api.grants(school, scope, 1L, user, role).groupIds().isEmpty());
    }

    @Test
    void grantsRejectForeignTargetsAndDoNotFollowAnAccountIntoATenant() {
        api.createRole(null, null, 1L, user, new EditRole("Analyst", Set.of(REPORT), null));
        long role = api.roles(null, null, 1L, user).roles().getFirst().id();
        api.createGroup(school, scope, 1L, user, new EditGroup("Team", Set.of(), null));
        long group = api.groups(school, scope, 1L, user).groups().getFirst().id();

        assertThrows(InvalidInputException.class,
                () -> api.assign(null,
                        null,
                        1L,
                        user,
                        role,
                        new EditGrants(Set.of(user), Set.of(group), 0L)));
        assertThrows(InvalidInputException.class,
                () -> api.assign(null,
                        null,
                        1L,
                        user,
                        role,
                        new EditGrants(Set.of(outsider), Set.of(), 0L)));
        assertThrows(StaleVersionException.class,
                () -> api.grants(school, scope, 1L, user, role));

        api.assign(null, null, 1L, user, role, new EditGrants(Set.of(user), Set.of(), 0L));
        assertEquals(Set.of(REPORT), api.permissions(null, null, 1L, user).keySet());
        assertTrue(api.permissions(school, scope, 1L, user).isEmpty());
        assertThrows(AccessDeniedException.class,
                () -> api.permissions(other, scope, 1L, user));

        api.deleteRole(null, null, 1L, user, role, 1);
        assertTrue(api.permissions(null, null, 1L, user).isEmpty());
    }

    @Test
    void ordinaryMembersCanReadOnlyTheirOwnCurrentPermissions() {
        var second = context.getBean(Workspaces.class).requireScope(user, other);
        assertTrue(api.permissions(other, second, 1L, user).isEmpty());
        assertThrows(AccessDeniedException.class, () -> api.grants(other, second, 1L, user, 1));

        jdbc.sql("UPDATE tenant_member SET session_version = session_version + 1 WHERE id = ?")
                .param(second.memberId())
                .update();
        assertThrows(AccessDeniedException.class,
                () -> api.permissions(other, second, 1L, user));
    }

    @Test
    void pluginAdministratorRequiresTheSelectedTenantAndOwningPlugin() {
        var request = new MockHttpServletRequest();
        var session = request.getSession();
        var access = new WorkspaceAccess(request, context.getBean(AccessManagement.class));
        var foreign = new Plugin(new PluginDescriptor("beta", "Beta", "1"), List.of(read));

        session.setAttribute(EntryAccess.ACTIVE_TENANT, scope);
        assertEquals(scope.memberId(), access.requireAdministrator(plugin, school).memberId());
        assertThrows(AccessDeniedException.class,
                () -> access.requireAdministrator(foreign, school));
        assertThrows(AccessDeniedException.class,
                () -> access.requireAdministrator(plugin, other));

        var second = context.getBean(Workspaces.class).requireScope(user, other);
        session.setAttribute(EntryAccess.ACTIVE_TENANT, second);
        assertThrows(AccessDeniedException.class,
                () -> access.requireAdministrator(plugin, other));
    }

    @Test
    void pluginChecksTheSelectedTenantAndCurrentGrantOnEveryCall() {
        var request = new MockHttpServletRequest();
        var session = request.getSession();
        var access = new WorkspaceAccess(request, context.getBean(AccessManagement.class));
        var foreign = new Plugin(new PluginDescriptor("beta", "Beta", "1"), List.of(read));

        api.createRole(null, null, 1L, user, new EditRole("Analyst", Set.of(REPORT), null));
        long analyst = api.roles(null, null, 1L, user).roles().getFirst().id();
        api.assign(null, null, 1L, user, analyst, new EditGrants(Set.of(user), Set.of(), 0L));
        assertEquals(user, access.requireBusinessUser(plugin, report).userId());

        assertThrows(AccessDeniedException.class,
                () -> access.requireTenantMember(plugin, school));
        session.setAttribute(EntryAccess.ACTIVE_TENANT, scope);
        assertEquals(scope.memberId(), access.requireTenantMember(plugin, school).memberId());
        assertThrows(AccessDeniedException.class,
                () -> access.requireTenantMember(foreign, school));
        assertThrows(AccessDeniedException.class,
                () -> access.requireTenantMember(plugin, other));
        assertThrows(AccessDeniedException.class,
                () -> access.requireBusinessUser(plugin, report));
        assertThrows(AccessDeniedException.class,
                () -> access.requireTenantMember(plugin, school, read));

        packages.create(1,
                new EditPackage("Basic", Set.of(READ), Set.of(school), null));
        api.createRole(school, scope, 1L, user, new EditRole("Reader", Set.of(READ), null));
        long role = api.roles(school, scope, 1L, user).roles().getFirst().id();
        api.assign(school,
                scope,
                1L,
                user,
                role,
                new EditGrants(Set.of(scope.memberId()), Set.of(), 0L));
        assertEquals(user, access.requireTenantMember(plugin, school, read).userId());
        var wrongScope = new Permission(
                Permission.Scope.BUSINESS,
                read.key(),
                read.en(),
                read.zh());
        assertThrows(AccessDeniedException.class,
                () -> access.requireTenantMember(plugin, school, wrongScope));
        assertThrows(AccessDeniedException.class,
                () -> access.requireTenantMember(foreign, school, read));

        api.deleteRole(school, scope, 1L, user, role, 1);
        assertThrows(AccessDeniedException.class,
                () -> access.requireTenantMember(plugin, school, read));
        assertEquals(school, access.requireTenantMember(plugin, school).tenantId());
    }
}
