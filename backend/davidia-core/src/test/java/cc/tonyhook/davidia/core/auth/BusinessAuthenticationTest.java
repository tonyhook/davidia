package cc.tonyhook.davidia.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import cc.tonyhook.davidia.core.entry.EntryFixtures;
import cc.tonyhook.davidia.core.entry.NamespaceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class BusinessAuthenticationTest {
    private final BusinessFixtures accounts = new BusinessFixtures();
    private final EntryAccess access = accounts.access;
    private final JdbcClient jdbc = accounts.jdbc;

    @Test
    void tenantSelectionSuspendsDomainAuthorityUntilExit() throws Exception {
        accounts.seedBusiness(1, "alpha", "business-test");
        var request = new MockHttpServletRequest();
        request.setServerName("alpha.localhost");
        var filter = new EntryRoleFilter(r -> true, access);
        var login = accounts.login(request.getServerName());
        var admin = PlatformRole.BIZ_ADMIN.authority();

        try {
            SecurityContextHolder.getContext().setAuthentication(login);
            request.getSession().setAttribute(EntryAccess.ACTIVE_TENANT, 42L);
            filter.doFilter(request,
                    new MockHttpServletResponse(),
                    (
                            req,
                            res) -> assertFalse(SecurityContextHolder.getContext()
                                    .getAuthentication()
                                    .getAuthorities()
                                    .contains(admin)));

            request.getSession().removeAttribute(EntryAccess.ACTIVE_TENANT);
            filter.doFilter(request,
                    new MockHttpServletResponse(),
                    (
                            req,
                            res) -> assertTrue(SecurityContextHolder.getContext()
                                    .getAuthentication()
                                    .getAuthorities()
                                    .contains(admin)));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void profileReportsAccountOwnershipIndependentlyOfRoles() {
        long namespace = accounts.seedBusiness(1, "alpha", "business-test");
        var host = "alpha.localhost";
        var principal = (AccountPrincipal) accounts.login(host).getPrincipal();
        jdbc.sql("DELETE FROM platform_role_grant").update();
        assertFalse(access.profile(principal, host).orElseThrow().tenantOwned());

        jdbc.sql("INSERT INTO tenant_info (namespace_id, name) VALUES (?, 'School')")
                .param(namespace)
                .update();
        long tenant = jdbc.sql("SELECT id FROM tenant_info").query(Long.class).single();
        jdbc.sql("""
                INSERT INTO iam_user (namespace_id, username, password_hash, owner_tenant_id)
                SELECT namespace_id, 'teacher', password_hash, ? FROM iam_user WHERE id = ?
                """).param(tenant).param(principal.userId()).update();

        var teacher = (AccountPrincipal) accounts.login(host, "teacher", "business-test")
                .getPrincipal();
        assertTrue(access.profile(teacher, host).orElseThrow().tenantOwned());
    }

    @Test
    void removingThePluginBlocksLoginAndExistingSessionsWithoutDeletingTheDomain() {
        accounts.seedBusiness(1, "alpha", "business-test");
        var host = "alpha.localhost";
        var session = accounts.login(host);
        var withoutPlugin = new EntryAccess(
                new UserRepository(jdbc),
                EntryFixtures.resolver(jdbc, "localhost"));

        assertTrue(withoutPlugin.login(host, "admin").isEmpty());
        assertTrue(withoutPlugin.roles(session, host).isEmpty());
        assertTrue(withoutPlugin.profile((AccountPrincipal) session.getPrincipal(), host)
                .isEmpty());

        assertTrue(accounts.canLogin(host));
        assertTrue(accounts.allowed(session, host));
    }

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
    void businessSessionsAreBoundToTheirEntry() {
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");

        var session = accounts.login("alpha.localhost");
        var principal = (AccountPrincipal) session.getPrincipal();

        var request = new MockHttpServletRequest();
        request.setServerName("alpha.localhost");
        var controller = new CurrentUserController(access);
        var profile = controller.me(principal, request);

        assertEquals(principal.userId(), profile.userId());
        assertEquals(1L, principal.bizId());
        assertEquals(principal.bizId(), profile.bizId());
        assertEquals("admin", profile.username());
        assertEquals("alpha", profile.entryName());
        assertEquals("alpha", profile.pluginSlug());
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
                new AccountPrincipal(
                        principal.userId(),
                        2L,
                        principal.sessionVersion(),
                        principal.bizSessionVersion()),
                null,
                session.getAuthorities());

        assertFalse(access.roles(wrongDomain, "alpha.localhost").isPresent());
        assertFalse(access.roles(wrongDomain, "beta.localhost").isPresent());

        jdbc.sql("UPDATE biz_domain SET enabled = FALSE WHERE id = 1").update();
        assertFalse(access.roles(session, "alpha.localhost").isPresent());

        assertTrue(access.login("alpha.localhost", "admin").isEmpty());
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
    @Test
    void refreshesBusinessGrantsWithoutRequiringAnotherLogin() {
        accounts.seedBusiness(1, "alpha", "business-test");
        var session = accounts.login("alpha.localhost");

        assertTrue(accounts.access.roles(session, "alpha.localhost")
                .orElseThrow()
                .contains(PlatformRole.BIZ_ADMIN));

        accounts.jdbc.sql("DELETE FROM platform_role_grant WHERE role_code='BIZ_ADMIN'")
                .update();
        assertTrue(accounts.access.roles(session, "alpha.localhost").orElseThrow().isEmpty());
    }
}
