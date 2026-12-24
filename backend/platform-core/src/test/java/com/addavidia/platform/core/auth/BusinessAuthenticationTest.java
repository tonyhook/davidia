package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import com.addavidia.platform.core.entry.NamespaceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class BusinessAuthenticationTest {
    private final BusinessFixtures accounts = new BusinessFixtures();
    private final EntryAccess access = accounts.access;
    private final JdbcClient jdbc = accounts.jdbc;

    @Test
    void usernamesAreUniqueWithinEachNamespace() {
        long namespaceId = accounts.seedBusiness(1, "alpha", "first-password");
        accounts.seedBusiness(2, "beta", "second-password");
        var users = new UserRepository(jdbc);

        assertThrows(DuplicateKeyException.class,
                () -> users.insertAccount(namespaceId, "admin", "unused", null));
        assertThrows(DuplicateKeyException.class,
                () -> new NamespaceRepository(jdbc).insertPrimaryNamespace(1));

        assertEquals(1L, access.login("alpha.localhost", "admin").orElseThrow().bizId());
        assertEquals(2L, access.login("beta.localhost", "admin").orElseThrow().bizId());
        assertThrows(BadCredentialsException.class,
                () -> accounts.login("beta.localhost", "first-password"));
    }

    @Test
    void onlyThePrimaryEntryCanExerciseBusinessAdministration() {
        long primary = accounts.seedBusiness(1, "alpha", "first-password");
        long secondary = accounts.addEntry(1, "sony.localhost");
        long userId = accounts.seedAccount(secondary, "admin");
        jdbc.sql("INSERT INTO platform_role_grant VALUES (?, 'BIZ_ADMIN')")
                .param(userId)
                .update();

        assertTrue(access.login("sony.localhost", "admin").isPresent());
        assertThrows(DataIntegrityViolationException.class,
                () -> accounts.addNamespaceMembership(primary, userId));
        accounts.addNamespaceMembership(secondary, userId);
        var member = accounts.login("sony.localhost");
        var principal = (AccountPrincipal) member.getPrincipal();
        assertTrue(access.profile(principal, "sony.localhost")
                .orElseThrow()
                .platformRoles()
                .isEmpty());
        assertFalse(member.getAuthorities().contains(PlatformRole.BIZ_ADMIN.authority()));
        assertTrue(access.roles(member, "sony.localhost").isPresent());
        assertFalse(access.roles(member, "alpha.localhost").isPresent());
        assertFalse(access
                .roles(accounts.login("alpha.localhost", "first-password"), "sony.localhost")
                .isPresent());
        jdbc.sql("UPDATE tenant_member SET enabled = FALSE WHERE user_id = ?")
                .param(userId)
                .update();
        assertTrue(access.roles(member, "sony.localhost").orElseThrow().isEmpty());
    }

    @Test
    void tenantOwnedAccountsCannotExerciseBusinessAdministrationAtThePrimaryEntry() {
        long namespace = accounts.seedBusiness(1, "alpha", "business-test");
        long userId = accounts.seedAccount(namespace, "member");
        long tenant = accounts.addNamespaceMembership(namespace, userId);
        jdbc.sql("UPDATE iam_user SET owner_tenant_id = ? WHERE id = ?")
                .param(tenant)
                .param(userId)
                .update();
        jdbc.sql("INSERT INTO platform_role_grant VALUES (?, 'BIZ_ADMIN')")
                .param(userId)
                .update();

        var session = accounts.login("alpha.localhost", "member", "business-test");
        var principal = (AccountPrincipal) session.getPrincipal();
        assertFalse(session.getAuthorities().contains(PlatformRole.BIZ_ADMIN.authority()));
        assertTrue(access.roles(session, "alpha.localhost").orElseThrow().isEmpty());
        assertTrue(access.profile(principal, "alpha.localhost")
                .orElseThrow()
                .platformRoles()
                .isEmpty());
    }

    @Test
    void businessSessionsAreBoundToTheirEntry() {
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");

        var session = accounts.login("alpha.localhost");
        var principal = (AccountPrincipal) session.getPrincipal();

        var request = new MockHttpServletRequest();
        request.setServerName("alpha.localhost");
        var controller = new CurrentUserController(access, new TenantRepository(jdbc));
        var profile = controller.me(principal, request);

        assertEquals(principal.userId(), profile.userId());
        assertEquals(1L, principal.bizId());
        assertEquals(principal.bizId(), profile.bizId());
        assertEquals("admin", profile.username());
        assertEquals("alpha", profile.entryName());
        assertEquals(Set.of(PlatformRole.BIZ_ADMIN), profile.platformRoles());
        assertTrue(session.getAuthorities()
                .contains(new SimpleGrantedAuthority("ROLE_BIZ_ADMIN")));

        assertTrue(access.roles(session, "alpha.localhost").isPresent());
        assertFalse(access.roles(session, "beta.localhost").isPresent());
        assertFalse(access.roles(session, "localhost").isPresent());

        request.setServerName("beta.localhost");
        assertThrows(AccessDeniedException.class, () -> controller.me(principal, request));
    }

    @Test
    void businessAccessRequiresTheCorrectEnabledDomain() {
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");
        var session = accounts.login("alpha.localhost");
        assertTrue(access.roles(session, "ALPHA.LOCALHOST.").isPresent());

        var principal = (AccountPrincipal) session.getPrincipal();
        var wrongDomain = UsernamePasswordAuthenticationToken.authenticated(
                new AccountPrincipal(principal.userId(), 2L, principal.sessionVersion()),
                null,
                session.getAuthorities());
        assertFalse(access.roles(wrongDomain, "alpha.localhost").isPresent());
        assertFalse(access.roles(wrongDomain, "beta.localhost").isPresent());

        jdbc.sql("UPDATE biz_domain SET enabled = FALSE WHERE id = 1").update();
        assertFalse(access.roles(session, "alpha.localhost").isPresent());

        jdbc.sql("UPDATE biz_domain SET enabled = TRUE WHERE id = 1").update();
        assertTrue(access.roles(session, "alpha.localhost").isPresent());
        assertTrue(
                access.roles(accounts.login("alpha.localhost"), "alpha.localhost").isPresent());
    }

    @Test
    void sameUsernameInAnotherBusinessDoesNotSupplyAMissingGrant() {
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");
        var session = accounts.login("alpha.localhost");
        var principal = (AccountPrincipal) session.getPrincipal();

        jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = ?")
                .param(principal.userId())
                .update();

        assertTrue(access.login("beta.localhost", "admin").isPresent());
        assertTrue(access.roles(session, "alpha.localhost").orElseThrow().isEmpty());
        assertTrue(access.login("alpha.localhost", "admin").isPresent());
    }

    @Test
    void businessAccountCanSignInWithoutGrants() {
        long namespaceId = accounts.seedBusiness(1, "alpha", "business-test");
        var session = accounts.login("alpha.localhost");
        var principal = (AccountPrincipal) session.getPrincipal();

        jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = ?")
                .param(principal.userId())
                .update();

        var credentials = new UserRepository(jdbc).findCredentials(namespaceId, "admin")
                .orElseThrow();
        assertTrue(credentials.getAuthorities().isEmpty());
        assertTrue(access.login("alpha.localhost", "admin").isPresent());
        assertTrue(access.roles(session, "alpha.localhost").orElseThrow().isEmpty());
    }

    @Test
    void membersCanSignInWithoutPlatformRolesOnlyWithinTheirDomain() {
        long namespaceId = accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");
        long userId = accounts.seedAccount(namespaceId, "listener");
        assertTrue(accounts.login("alpha.localhost", "listener", "business-test")
                .isAuthenticated());

        assertThrows(DataIntegrityViolationException.class,
                () -> accounts.addMembership(2, userId));
        assertTrue(access.login("alpha.localhost", "listener").isPresent());
        assertTrue(access.login("beta.localhost", "listener").isEmpty());

        long tenantId = accounts.addMembership(1, userId);
        var session = accounts.login("alpha.localhost", "listener", "business-test");
        var principal = (AccountPrincipal) session.getPrincipal();
        assertTrue(session.isAuthenticated());
        assertEquals(1, session.getAuthorities().size());
        assertEquals(FactorGrantedAuthority.PASSWORD_AUTHORITY,
                session.getAuthorities().iterator().next().getAuthority());

        assertTrue(access.roles(session, "alpha.localhost").isPresent());
        assertFalse(access.roles(session, "beta.localhost").isPresent());
        assertFalse(access.roles(session, "localhost").isPresent());
        assertTrue(access.profile(principal, "alpha.localhost")
                .orElseThrow()
                .platformRoles()
                .isEmpty());
        assertTrue(access.profile(principal, "beta.localhost").isEmpty());

        jdbc.sql("UPDATE tenant_member SET enabled = FALSE WHERE tenant_id = ?")
                .param(tenantId)
                .update();
        assertTrue(access.roles(session, "alpha.localhost").orElseThrow().isEmpty());
        assertTrue(access.profile(principal, "alpha.localhost").isPresent());
        assertTrue(access.login("alpha.localhost", "listener").isPresent());
    }

    @Test
    void listsOnlyActiveMembershipsEvenForBusinessAdministrators() {
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");

        var session = accounts.login("alpha.localhost");
        var principal = (AccountPrincipal) session.getPrincipal();
        var tenants = new TenantRepository(jdbc);
        var controller = new CurrentUserController(access, tenants);

        tenants.insert(tenants.findEntries(1).getFirst().namespaceId(), "Unassigned");
        assertTrue(controller.tenants(principal).isEmpty());

        long first = accounts.addMembership(1, principal.userId());
        long second = accounts.addMembership(1, principal.userId());
        assertThrows(DataIntegrityViolationException.class,
                () -> accounts.addMembership(2, principal.userId()));
        var firstTenant = new AccessibleTenant(first, "First");
        var secondTenant = new AccessibleTenant(second, "First");
        assertEquals(List.of(firstTenant, secondTenant), controller.tenants(principal));

        jdbc.sql("UPDATE tenant_member SET enabled = FALSE WHERE tenant_id = ?")
                .param(first)
                .update();
        assertEquals(List.of(secondTenant), controller.tenants(principal));

        tenants.update(1, second, "Second", false, 0);
        assertTrue(controller.tenants(principal).isEmpty());
    }

    @Test
    void disablingTheLastTenantPreservesAccountAccess() {
        long namespaceId = accounts.seedBusiness(1, "alpha", "business-test");
        long userId = accounts.seedAccount(namespaceId, "operator");
        long first = accounts.addMembership(1, userId);
        long second = accounts.addMembership(1, userId);
        var session = accounts.login("alpha.localhost", "operator", "business-test");

        jdbc.sql("DELETE FROM tenant_member WHERE tenant_id = ?")
                .param(first)
                .update();
        assertTrue(access.roles(session, "alpha.localhost").isPresent());

        jdbc.sql("UPDATE tenant_info SET enabled = FALSE WHERE id = ?")
                .param(second)
                .update();
        assertTrue(access.roles(session, "alpha.localhost").orElseThrow().isEmpty());
        assertTrue(access.login("alpha.localhost", "operator").isPresent());
        assertTrue(access.profile((AccountPrincipal) session.getPrincipal(), "alpha.localhost")
                .isPresent());
        assertTrue(accounts.canLogin("alpha.localhost"));
    }

    @Test
    void additionalRolesDoNotChangeTheBusinessAccountScope() {
        long namespaceId = accounts.seedBusiness(1, "alpha", "business-test");
        jdbc.sql("""
                INSERT INTO platform_role_grant
                SELECT id, 'GLOBAL_ADMIN' FROM iam_user WHERE namespace_id = ?
                """)
                .param(namespaceId)
                .update();

        var session = accounts.login("alpha.localhost");
        assertTrue(session.getAuthorities()
                .contains(new SimpleGrantedAuthority("ROLE_GLOBAL_ADMIN")));
        assertTrue(access.roles(session, "alpha.localhost").isPresent());

        var principal = (AccountPrincipal) session.getPrincipal();
        assertEquals(Set.of(PlatformRole.BIZ_ADMIN, PlatformRole.GLOBAL_ADMIN),
                access.profile(principal, "alpha.localhost").orElseThrow().platformRoles());
        assertFalse(access.roles(session, "localhost").isPresent());
    }
}
