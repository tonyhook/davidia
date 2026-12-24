package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import com.addavidia.platform.core.biz.BusinessPluginRepository;
import com.addavidia.platform.core.entry.NamespaceRepository;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.StaleVersionException;
import com.addavidia.platform.core.plugin.BusinessPlugin;
import com.addavidia.platform.core.plugin.PermissionResource;
import com.addavidia.platform.core.plugin.PluginDescriptor;
import com.addavidia.platform.core.plugin.PluginRegistry;
import com.addavidia.platform.sample.FixturePlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class TenantAccessTest {
    private static final String READ = "example:record:read";

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final BusinessFixtures accounts = new BusinessFixtures();
    private final JdbcClient jdbc = accounts.jdbc;
    private TenantAccess access;
    private Authentication session;
    private AccountPrincipal principal;

    @BeforeEach
    void setup() {
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");
        session = accounts.login("alpha.localhost");
        principal = (AccountPrincipal) session.getPrincipal();
        accounts.installTenantAuthorization();

        context.registerBean(BusinessPlugin.class,
                () -> new FixturePlugin(
                        new PluginDescriptor("example", "Example", "1"),
                        List.of(new PermissionResource(
                                "record:read",
                                "Read records",
                                "查看记录"))));
        context.registerBean(JdbcClient.class, () -> jdbc);
        context.register(PluginRegistry.class,
                TenantPermissionRepository.class,
                TenantAccess.class);
        context.refresh();
        access = context.getBean(TenantAccess.class);

        jdbc.sql("INSERT INTO biz_plugin (biz_id, plugin_slug) VALUES (1, 'example')").update();
        jdbc.sql("""
                INSERT INTO tenant_info (id, namespace_id, name) VALUES
                    (10, 2, 'First'), (20, 2, 'Second'), (30, 3, 'Third')
                """).update();
        jdbc.sql("""
                INSERT INTO tenant_member (id, tenant_id, user_id, namespace_id) VALUES
                    (101, 10, 1, 2), (201, 20, 1, 2), (301, 30, 2, 3)
                """).update();

        jdbc.sql("""
                INSERT INTO biz_package (id, biz_id, name) VALUES
                    (11, 1, 'Base'), (12, 1, 'Extra'), (13, 2, 'Other')
                """).update();
        jdbc.sql("""
                INSERT INTO tenant_role (id, tenant_id, name) VALUES
                    (31, 10, 'Reader'), (32, 20, 'Reader'), (33, 10, 'Editor')
                """).update();
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void rejectsGrantsAcrossDomainsAndTenants() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_package_grant VALUES (1, 10, 13, 2)")
                        .update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_package_grant VALUES (2, 10, 13, 2)")
                        .update());

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_role_grant VALUES (10, 101, 32)").update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_role_grant VALUES (20, 101, 32)").update());
        assertThrows(DuplicateKeyException.class,
                () -> jdbc.sql(
                        "INSERT INTO tenant_role (id, tenant_id, name) VALUES (34, 10, 'Reader')")
                        .update());
    }

    @Test
    void platformRolesFollowTheActiveMemberWithoutPluginOrPackageGrants() {
        var request = new MockHttpServletRequest();
        var controller = new TenantWorkspaceController(new TenantRepository(jdbc), access);
        jdbc.sql("DELETE FROM biz_plugin").update();
        jdbc.sql("INSERT INTO tenant_platform_role_grant VALUES (101,'TENANT_ADMIN')").update();
        var first = controller.open(principal, 10, request);
        assertEquals(List.of("TENANT_ADMIN"), first.platformRoles());
        var workspace = request.getSession();
        var admin = TenantPlatformRole.TENANT_ADMIN;
        access.requireRole(session, workspace, 10, admin);

        assertTrue(controller.open(principal, 20, request).platformRoles().isEmpty());
        assertThrows(AccessDeniedException.class,
                () -> access.requireRole(session, workspace, 10, admin));
        assertThrows(AccessDeniedException.class,
                () -> access.requireRole(session, workspace, 20, admin));

        controller.open(principal, 10, request);
        jdbc.sql("UPDATE tenant_member SET enabled = FALSE WHERE id = 101").update();
        assertThrows(AccessDeniedException.class,
                () -> access.requireRole(session, workspace, 10, admin));
        jdbc.sql("UPDATE tenant_member SET enabled = TRUE WHERE id = 101").update();
        jdbc.sql("DELETE FROM tenant_platform_role_grant").update();
        assertThrows(AccessDeniedException.class,
                () -> access.requireRole(session, workspace, 10, admin));
    }

    @Test
    void requiresTheSamePermissionFromPackagesAndBusinessRoles() {
        jdbc.sql("""
                INSERT INTO tenant_platform_role_grant VALUES
                    (101, 'TENANT_ADMIN'), (101, 'TENANT_AUDITOR')
                """).update();
        jdbc.sql("INSERT INTO tenant_package_grant VALUES (1, 10, 11, 2), (1, 10, 12, 2)")
                .update();
        jdbc.sql("INSERT INTO biz_package_permission VALUES (12, ?)")
                .param(READ)
                .update();
        assertFalse(access.allows(principal, 10, READ));

        jdbc.sql("INSERT INTO tenant_role_grant VALUES (10, 101, 33), (20, 201, 32)").update();
        jdbc.sql("""
                INSERT INTO tenant_role_permission VALUES
                    (33, 'example:record:write'), (31, ?), (32, ?)
                """)
                .param(READ)
                .param(READ)
                .update();
        assertFalse(access.allows(principal, 10, READ));
        assertFalse(access.allows(principal, 20, READ));

        jdbc.sql("INSERT INTO tenant_role_grant VALUES (10, 101, 31)").update();
        assertTrue(access.allows(principal, 10, READ));
        assertFalse(access.allows(principal, 20, READ));
        assertFalse(access.allows(
                (AccountPrincipal) accounts.login("beta.localhost").getPrincipal(),
                10,
                READ));
    }

    @Test
    void membershipWithoutAnAdministrativeRoleCanUseGrantedPermissions() {
        grantRead();
        jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = 1").update();
        var member = (AccountPrincipal) accounts.login("alpha.localhost").getPrincipal();
        assertTrue(access.allows(member, 10, READ));

        jdbc.sql("DELETE FROM tenant_role_grant WHERE member_id = 101").update();
        assertFalse(access.allows(member, 10, READ));
    }

    @Test
    void appliesPackageEditsAndRevocationsWithoutRebuildingRoleGrants() {
        grantRead();
        jdbc.sql("INSERT INTO tenant_package_grant VALUES (1, 10, 12, 2)").update();
        jdbc.sql("INSERT INTO biz_package_permission VALUES (12, ?)")
                .param(READ)
                .update();
        jdbc.sql("DELETE FROM tenant_package_grant WHERE package_id = 11").update();
        assertTrue(access.allows(principal, 10, READ));

        jdbc.sql("DELETE FROM biz_package_permission WHERE package_id = 12").update();
        assertFalse(access.allows(principal, 10, READ));
        jdbc.sql("INSERT INTO biz_package_permission VALUES (12, ?)")
                .param(READ)
                .update();
        assertTrue(access.allows(principal, 10, READ));

        jdbc.sql("DELETE FROM tenant_package_grant WHERE tenant_id = 10").update();
        assertFalse(access.allows(principal, 10, READ));
        jdbc.sql("INSERT INTO tenant_package_grant VALUES (1, 10, 11, 2)").update();
        assertTrue(access.allows(principal, 10, READ));
    }

    @Test
    void requiresRegisteredPermissionsAndAnActivePlugin() {
        grantRead();
        jdbc.sql("INSERT INTO biz_package_permission VALUES (11, 'example:record:write')")
                .update();
        jdbc.sql("INSERT INTO tenant_role_permission VALUES (31, 'example:record:write')")
                .update();
        assertFalse(access.allows(principal, 10, "example:record:write"));

        jdbc.sql("UPDATE biz_plugin SET enabled = FALSE").update();
        assertFalse(access.allows(principal, 10, READ));
        jdbc.sql("UPDATE biz_plugin SET enabled = TRUE").update();
        assertTrue(access.allows(principal, 10, READ));
    }

    @Test
    void switchingTenantsRotatesTheSessionAndRejectsStaleRequests() {
        grantRead();
        var request = new MockHttpServletRequest();
        var controller = new TenantWorkspaceController(new TenantRepository(jdbc), access);
        var first = controller.open(principal, 10, request);
        var original = request.getSession().getId();
        assertEquals(List.of(READ), first.permissions());
        access.requirePermission(session, request.getSession(), 10, READ);

        assertThrows(AccessDeniedException.class,
                () -> controller.open(principal, 30, request));
        access.requirePermission(session, request.getSession(), 10, READ);

        var second = controller.open(principal, 20, request);
        assertTrue(second.permissions().isEmpty());
        assertNotEquals(original, request.getSession().getId());
        assertThrows(AccessDeniedException.class,
                () -> access.requirePermission(session, request.getSession(), 10, READ));
    }

    @Test
    void memberOnlyRequiresAnActiveMembershipAndPluginWithoutAnyPackage() {
        var workspace = new MockHttpServletRequest().getSession();
        workspace.setAttribute(TenantAccess.ACTIVE_TENANT, 10L);
        access.requireMember(session, workspace, 10, "example");
        assertThrows(AccessDeniedException.class,
                () -> access.requirePermission(session, workspace, 10, READ));
        assertThrows(AccessDeniedException.class,
                () -> access.requireMember(session, workspace, 20, "example"));
        assertThrows(AccessDeniedException.class,
                () -> access.requireMember(session, workspace, 10, "other"));

        jdbc.sql("UPDATE tenant_member SET enabled = FALSE WHERE id = 101").update();
        assertThrows(AccessDeniedException.class,
                () -> access.requireMember(session, workspace, 10, "example"));
    }

    @Test
    void checksMembershipTenantAndBusinessOnEveryRequest() {
        grantRead();
        assertTrue(access.allows(principal, 10, READ));
        jdbc.sql("UPDATE tenant_member SET enabled = FALSE WHERE id = 101").update();
        assertFalse(access.allows(principal, 10, READ));
        jdbc.sql("UPDATE tenant_member SET enabled = TRUE WHERE id = 101").update();

        jdbc.sql("UPDATE tenant_info SET enabled = FALSE WHERE id = 10").update();
        assertFalse(access.allows(principal, 10, READ));
        jdbc.sql("UPDATE tenant_info SET enabled = TRUE WHERE id = 10").update();
        assertTrue(access.allows(principal, 10, READ));

        jdbc.sql("UPDATE biz_domain SET enabled = FALSE WHERE id = 1").update();
        assertFalse(access.allows(principal, 10, READ));
        jdbc.sql("UPDATE biz_domain SET enabled = TRUE WHERE id = 1").update();
        assertTrue(access.allows(principal, 10, READ));
    }

    private void grantRead() {
        jdbc.sql("INSERT INTO biz_package_permission VALUES (11, ?)")
                .param(READ)
                .update();
        jdbc.sql("INSERT INTO tenant_role_permission VALUES (31, ?)")
                .param(READ)
                .update();
        jdbc.sql("INSERT INTO tenant_role_grant VALUES (10, 101, 31)").update();
        jdbc.sql("INSERT INTO tenant_package_grant VALUES (1, 10, 11, 2)").update();
    }

    @EnableMethodSecurity
    static class Security {
    }

    @Test
    void coreControlsPluginAvailabilityAndOrder() throws Exception {
        jdbc.sql("INSERT INTO iam_user(id,namespace_id,username) VALUES (99,1,'root')")
                .update();
        jdbc.sql("INSERT INTO platform_role_grant VALUES (99,'GLOBAL_ADMIN')").update();
        var core = new AccountPrincipal(99, null, 0);
        var service = new DomainPluginService(
                new NamespaceRepository(jdbc),
                new BusinessPluginRepository(jdbc),
                context.getBean(PluginRegistry.class));
        var binding = new BusinessPluginRepository.Binding("example", true, 3, null);
        try (var api = new AnnotationConfigApplicationContext()) {
            api.register(Security.class, DomainPluginController.class);
            api.registerBean(DomainPluginService.class, () -> service);
            api.refresh();
            var controller = api.getBean(DomainPluginController.class);
            SecurityContextHolder.getContext().setAuthentication(session);
            assertThrows(AccessDeniedException.class, () -> controller.list(2));
            assertThrows(AccessDeniedException.class,
                    () -> controller.save(2, binding));

            var root = UsernamePasswordAuthenticationToken.authenticated(core,
                    null,
                    List.of(PlatformRole.GLOBAL_ADMIN.authority()));
            SecurityContextHolder.getContext().setAuthentication(root);
            var created = controller.save(2, binding);
            assertEquals(0L, created.version());
            assertEquals(created, controller.list(2).getFirst().binding());
            assertThrows(StaleVersionException.class, () -> controller.save(2, binding));
            var saved = controller.save(
                    2,
                    new BusinessPluginRepository.Binding(
                            "example",
                            false,
                            4,
                            created.version()));
            assertEquals(1L, saved.version());
            assertThrows(StaleVersionException.class, () -> controller.save(2, created));
            assertEquals(saved, controller.list(2).getFirst().binding());
            assertFalse(controller.list(2).getFirst().binding().enabled());
            assertTrue(controller.list(1).getFirst().binding().enabled());
            var filter = new EntryRoleFilter(ignored -> true, accounts.access);
            filter.doFilter(new MockHttpServletRequest(),
                    new MockHttpServletResponse(),
                    (request, response) -> {
                        jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = 99").update();
                        assertEquals(2L, controller.save(2, saved).version());
                    });
            filter.doFilter(new MockHttpServletRequest(),
                    new MockHttpServletResponse(),
                    (request, response) -> {
                        assertThrows(AccessDeniedException.class,
                                () -> controller.save(2, saved));
                    });
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private GrantService grantService() {
        return new GrantService(
                new NamespaceRepository(jdbc),
                new AccountDirectoryRepository(jdbc),
                new GrantRepository(jdbc),
                new BusinessPluginRepository(jdbc),
                context.getBean(PluginRegistry.class));
    }

    @Test
    void staleEditorsCannotRestoreRevokedMembershipsOrPackages() {
        var service = grantService();
        new TenantRepository(jdbc).grantRole(101, TenantPlatformRole.TENANT_ADMIN);
        var offer = new GrantService.Edit("Offer", Set.of(READ), Set.of(10L), null);
        var readers = new GrantService.Edit("Readers", Set.of(READ), Set.of(101L), null);
        long pack = service.save(principal, null, null, offer);
        long role = service.save(principal, 10L, null, readers);
        assertTrue(access.allows(principal, 10, READ));

        var stale = service.list(1, 10L)
                .definitions()
                .stream()
                .filter(d -> d.id() == role)
                .findFirst()
                .orElseThrow();
        assertThrows(InvalidInputException.class,
                () -> service.save(principal, 10L, role, readers));
        service.save(principal,
                10L,
                role,
                new GrantService.Edit("Readers", Set.of(READ), Set.of(), stale.version()));
        var rename = new GrantService.Edit(
                "Renamed",
                stale.permissions(),
                stale.targets(),
                stale.version());
        assertThrows(StaleVersionException.class,
                () -> service.save(principal, 10L, role, rename));
        assertFalse(access.allows(principal, 10, READ));

        var current = service.list(1, 10L)
                .definitions()
                .stream()
                .filter(d -> d.id() == role)
                .findFirst()
                .orElseThrow();
        assertEquals(1, current.version());
        assertEquals("Readers", current.name());
        assertTrue(current.targets().isEmpty());
        service.save(principal,
                10L,
                role,
                new GrantService.Edit(
                        "Readers",
                        Set.of(READ),
                        Set.of(101L),
                        current.version()));
        assertTrue(access.allows(principal, 10, READ));

        service.save(principal,
                null,
                pack,
                new GrantService.Edit("Offer", Set.of(READ), Set.of(), 0L));
        assertThrows(StaleVersionException.class,
                () -> service.save(principal,
                        null,
                        pack,
                        new GrantService.Edit("Renamed", Set.of(READ), Set.of(10L), 0L)));
        assertFalse(access.allows(principal, 10, READ));
    }

    @Test
    void managementEnforcesScopeAndRetainsUnavailablePermissions() {
        var service = grantService();
        var offer = new GrantService.Edit("Offer", Set.of(READ), Set.of(10L), null);
        var role = new GrantService.Edit("Readers", Set.of(READ), Set.of(101L), null);
        var workspace = new MockHttpServletRequest().getSession();
        workspace.setAttribute(TenantAccess.ACTIVE_TENANT, 10L);
        assertThrows(AccessDeniedException.class,
                () -> access
                        .requireRole(session, workspace, 10, TenantPlatformRole.TENANT_ADMIN));
        new TenantRepository(jdbc).grantRole(101, TenantPlatformRole.TENANT_ADMIN);
        assertThrows(InvalidInputException.class,
                () -> service.save(principal, 10L, null, role));
        assertThrows(InvalidInputException.class,
                () -> service.save(principal,
                        null,
                        null,
                        new GrantService.Edit("Foreign", Set.of(), Set.of(30L), null)));
        long pack = service.save(principal, null, null, offer);
        assertThrows(InvalidInputException.class,
                () -> service.save(principal,
                        10L,
                        null,
                        new GrantService.Edit("Foreign", Set.of(), Set.of(201L), null)));
        long id = service.save(principal, 10L, null, role);
        assertTrue(access.allows(principal, 10, READ));
        service.save(principal,
                null,
                pack,
                new GrantService.Edit("Offer", Set.of(), Set.of(10L), 0L));
        assertFalse(access.allows(principal, 10, READ));
        assertFalse(service.list(principal.bizId(), 10L).permissions().getFirst().available());
        service.save(principal,
                10L,
                id,
                new GrantService.Edit(role.name(), role.permissions(), role.targets(), 0L));
        assertThrows(InvalidInputException.class,
                () -> service.save(principal, 10L, null, role));
        service.save(principal,
                null,
                pack,
                new GrantService.Edit(offer.name(), offer.permissions(), offer.targets(), 1L));
        assertTrue(access.allows(principal, 10, READ));
    }
}
