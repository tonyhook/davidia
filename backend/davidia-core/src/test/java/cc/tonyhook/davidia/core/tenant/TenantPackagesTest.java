package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import cc.tonyhook.davidia.core.tenant.TenantPackages.EditPackage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

class TenantPackagesTest {
    private record Plugin(PluginDescriptor descriptor,
            List<Permission> permissions) implements BusinessPlugin {
    }

    private static final String CONSUMER_READ = "alpha:consumer:record:read";
    private static final String READ = "alpha:record:read";
    private static final String WRITE = "alpha:record:write";
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final BusinessFixtures accounts = new BusinessFixtures();
    private PackageController api;
    private TenantPackages packages;
    private long school;
    private long other;

    @BeforeEach
    void setup() {
        var read = new Permission(
                Permission.Scope.TENANT,
                "record:read",
                "Read",
                "查看");
        var write = new Permission(
                Permission.Scope.TENANT,
                "record:write",
                "Write",
                "编辑");
        var report = new Permission(
                Permission.Scope.BUSINESS,
                "report:read",
                "Report",
                "报表");
        var consumerRead = new Permission(
                Permission.Scope.CONSUMER,
                "record:read",
                "Read records",
                "查看记录");
        var alpha = new Plugin(
                new PluginDescriptor("alpha", "Alpha", "1"),
                List.of(read, write, report, consumerRead));
        var beta = new Plugin(new PluginDescriptor("beta", "Beta", "1"), List.of(read));

        accounts.register(context);
        context.registerBean(PluginRegistry.class,
                () -> new PluginRegistry(List.of(alpha, beta)));
        context.register(TenantManagementTest.Security.class,
                TenantRepository.class,
                TenantPackages.class,
                MemberRepository.class,
                TenantPermissionController.class,
                PackageController.class);
        context.refresh();

        api = context.getBean(PackageController.class);
        packages = context.getBean(TenantPackages.class);
        var tenants = context.getBean(TenantRepository.class);
        school = tenants.insert(accounts.seedBusiness(1, "alpha", "business-test"), "School");
        other = tenants.insert(accounts.seedBusiness(2, "beta", "business-test"), "Other");
        SecurityContextHolder.getContext().setAuthentication(accounts.login("alpha.localhost"));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void onlyBusinessAdministratorsCanManageTheirOwnTenantCatalog() {
        assertEquals(Set.of(READ, WRITE, CONSUMER_READ), api.permissions(1L).keySet());
        assertThrows(AccessDeniedException.class, () -> api.permissions(2L));

        for (String key : List
                .of("alpha:report:read", "beta:record:read", "alpha:unknown:key")) {
            var invalid = new EditPackage("Basic", Set.of(key), Set.of(school), null);
            assertThrows(InvalidInputException.class, () -> api.create(invalid, 1L));
        }

        assertTrue(api.list(1L).isEmpty());
        accounts.global();
        assertThrows(AccessDeniedException.class, () -> api.list(1L));
    }

    @Test
    void packagesKeepConsumerAndAdminEntitlementsSeparate() {
        var plan = api.create(new EditPackage("Basic", Set.of(READ), Set.of(school), null), 1L);
        assertTrue(packages.availableForConsumers(1, school).isEmpty());
        api.update(plan.id(),
                new EditPackage("Basic", Set.of(CONSUMER_READ), Set.of(school), 0L),
                1L);
        assertTrue(packages.available(1, school).isEmpty());
        assertEquals(Set.of(CONSUMER_READ), packages.availableForConsumers(1, school).keySet());
        assertTrue(packages.availableForConsumers(1, other).isEmpty());
        api.update(plan.id(),
                new EditPackage("Basic", Set.of(CONSUMER_READ), Set.of(), 1L),
                1L);
        assertTrue(packages.availableForConsumers(1, school).isEmpty());
    }

    @Test
    void withdrawingOnePackageRetainsPermissionsCoveredByAnother() {
        var basic = new EditPackage("Basic", Set.of(READ), Set.of(school), null);
        var first = api.create(basic, 1L);
        var second = api.create(
                new EditPackage("Extra", Set.of(READ, WRITE), Set.of(school), null),
                1L);
        assertEquals(List.of(first, second), api.list(1L));
        assertEquals(Set.of(READ, WRITE), packages.available(1, school).keySet());
        assertTrue(packages.available(2, school).isEmpty());

        api.update(second.id(), new EditPackage("Extra", Set.of(WRITE), Set.of(), 0L), 1L);
        assertEquals(Set.of(READ), packages.available(1, school).keySet());
        api.update(first.id(), new EditPackage("Basic", Set.of(), Set.of(school), 0L), 1L);
        assertTrue(packages.available(1, school).isEmpty());
    }

    @Test
    void rejectsStaleEditsAndRollsBackCrossDomainAssignments() {
        var input = new EditPackage("Basic", Set.of(READ), Set.of(school), null);
        var plan = api.create(input, 1L);
        assertThrows(ResourceConflictException.class, () -> api.create(input, 1L));

        var invalid = new EditPackage("Invalid", Set.of(WRITE), Set.of(school, other), 0L);
        assertThrows(InvalidInputException.class, () -> api.update(plan.id(), invalid, 1L));
        assertEquals(List.of(plan), api.list(1L));

        var edit = new EditPackage("Next", Set.of(WRITE), Set.of(school), 0L);
        var saved = api.update(plan.id(), edit, 1L);
        assertThrows(StaleVersionException.class, () -> api.update(plan.id(), edit, 1L));
        assertEquals(List.of(saved), api.list(1L));

        SecurityContextHolder.getContext().setAuthentication(accounts.login("beta.localhost"));
        assertTrue(api.list(2L).isEmpty());
        var foreign = new EditPackage("Other", Set.of(), Set.of(other), 1L);
        assertThrows(StaleVersionException.class, () -> api.update(plan.id(), foreign, 2L));
        assertEquals(Set.of(WRITE), packages.available(1, school).keySet());
    }

    @Test
    void administratorSeesOnlyTheActiveTenantsCurrentPermissions() {
        var jdbc = context.getBean(JdbcClient.class);
        var tenants = context.getBean(TenantRepository.class);
        var endpoint = context.getBean(TenantPermissionController.class);
        long namespace = tenants.findEntries(1).getFirst().namespaceId();
        long user = tenants.candidates(1, namespace).getFirst().id();
        long member = tenants.insertMember(namespace, school, user);
        var scope = new Workspaces(jdbc).requireScope(user, school);
        var input = new EditPackage("Basic", Set.of(READ), Set.of(school), null);
        var plan = api.create(input, 1L);

        assertThrows(AccessDeniedException.class,
                () -> endpoint.permissions(scope, school, user, 1L));
        tenants.grantRole(member, TenantPlatformRole.TENANT_ADMIN);
        assertThrows(AccessDeniedException.class,
                () -> endpoint.permissions(null, school, user, 1L));
        assertThrows(AccessDeniedException.class,
                () -> endpoint.permissions(scope, other, user, 1L));
        assertEquals(Set.of(READ), endpoint.permissions(scope, school, user, 1L).keySet());

        api.update(plan.id(), new EditPackage("Basic", Set.of(READ), Set.of(), 0L), 1L);
        assertTrue(endpoint.permissions(scope, school, user, 1L).isEmpty());

        tenants.update(1, school, "School", false, 0);
        tenants.update(1, school, "School", true, 1);
        assertThrows(AccessDeniedException.class,
                () -> endpoint.permissions(scope, school, user, 1L));
    }

    @Test
    void removedPluginDeclarationsStopContributingWithoutDeletingThePackage() {
        var input = new EditPackage("Basic", Set.of(READ), Set.of(school), null);
        var plan = api.create(input, 1L);
        var empty = new TenantPackages(
                context.getBean(JdbcClient.class),
                new PluginRegistry(List.of()));

        assertTrue(empty.available(1, school).isEmpty());
        assertEquals(List.of(plan), empty.list(1));
    }
}
