package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.StaleVersionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.EnableTransactionManagement;

class TenantManagementTest {
    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @EnableTransactionManagement
    static class Security {
    }

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final BusinessFixtures accounts = new BusinessFixtures();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private TenantManagementController tenantApi;

    @BeforeEach
    void setup() {
        accounts.register(context);
        context.register(Security.class,
                TenantManagementController.class,
                TenantManagementService.class,
                TenantRepository.class);
        context.refresh();

        tenantApi = context.getBean(TenantManagementController.class);
        accounts.global();
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void operatorsManageOnlyTheirOwnTenantsWithoutMembership() {
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");
        assertThrows(AccessDeniedException.class, () -> tenantApi.tenants(null));

        var alpha = login("alpha.localhost");
        var alphaPrincipal = (AccountPrincipal) alpha.getPrincipal();
        assertTrue(tenantApi.tenants(alphaPrincipal).isEmpty());
        var tenant = tenantApi.createTenant(new TenantManagement.CreateTenant("First", null),
                alphaPrincipal);

        var beta = (AccountPrincipal) login("beta.localhost").getPrincipal();
        assertTrue(tenantApi.tenants(beta).isEmpty());
        assertThrows(ResourceNotFoundException.class,
                () -> tenantApi.editTenant(tenant.id(),
                        new TenantManagement.EditTenant("Other", false, tenant.version()),
                        beta));
        assertEquals(tenant,
                tenantApi
                        .tenants((AccountPrincipal) login("alpha.localhost").getPrincipal())
                        .getFirst());
    }

    @Test
    void primaryAdministratorSelectsAnEntryOnlyWithinTheCurrentBusiness() {
        accounts.seedBusiness(1, "alpha", "business-test");
        long other = accounts.seedBusiness(2, "beta", "business-test");
        long sony = accounts.addEntry(1, "sony.localhost");
        var principal = (AccountPrincipal) login("alpha.localhost").getPrincipal();
        var entries = tenantApi.entries(principal);
        assertEquals(2, entries.size());
        assertTrue(entries.getFirst().primaryEntry());
        assertEquals("sony.localhost", entries.getLast().host());

        assertThrows(InvalidInputException.class,
                () -> tenantApi.createTenant(new TenantManagement.CreateTenant("Missing", null),
                        principal));
        assertThrows(InvalidInputException.class,
                () -> tenantApi.createTenant(
                        new TenantManagement.CreateTenant("Outside", other),
                        principal));
        var tenant = tenantApi.createTenant(new TenantManagement.CreateTenant("Studio", sony),
                principal);
        assertEquals("sony.localhost", tenant.host());
        assertEquals(1, tenantApi.tenants(principal).size());
        var edited = tenantApi.editTenant(tenant.id(),
                new TenantManagement.EditTenant("Sony", true, tenant.version()),
                principal);
        assertEquals(sony, edited.namespaceId());
        assertEquals(tenant.version() + 1, edited.version());
        assertThrows(StaleVersionException.class,
                () -> tenantApi.editTenant(tenant.id(),
                        new TenantManagement.EditTenant("Old", false, tenant.version()),
                        principal));
        assertEquals(edited, tenantApi.tenants(principal).getFirst());
        assertTrue(new TenantRepository(accounts.jdbc).findForMember(1, principal.userId())
                .isEmpty());
    }

    @Test
    void refreshesBusinessAdministrationWithoutChangingTheLoginSession() throws Exception {
        accounts.seedBusiness(1, "alpha", "business-test");
        var original = login("alpha.localhost");
        var admin = (AccountPrincipal) original.getPrincipal();
        accounts.addMembership(1, admin.userId());
        accounts.jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = ?")
                .param(admin.userId())
                .update();

        var member = login("alpha.localhost");
        var filter = new EntryRoleFilter(ignored -> true, accounts.access);
        var response = new MockHttpServletResponse();
        assertThrows(AccessDeniedException.class, () -> tenantApi.tenants(admin));

        accounts.jdbc.sql("INSERT INTO platform_role_grant VALUES (?, 'BIZ_ADMIN')")
                .param(admin.userId())
                .update();
        filter.doFilter(request, response, (req, res) -> {
            var current = SecurityContextHolder.getContext().getAuthentication();
            assertTrue(current.getAuthorities().containsAll(member.getAuthorities()));
            assertEquals(1, tenantApi.tenants(admin).size());
        });
        assertSame(member, SecurityContextHolder.getContext().getAuthentication());
        assertFalse(member.getAuthorities().contains(PlatformRole.BIZ_ADMIN.authority()));

        accounts.jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = ?")
                .param(admin.userId())
                .update();
        SecurityContextHolder.getContext().setAuthentication(original);
        filter.doFilter(request, response, (req, res) -> {
            var current = SecurityContextHolder.getContext().getAuthentication();
            assertFalse(current.getAuthorities().contains(PlatformRole.BIZ_ADMIN.authority()));
            assertThrows(AccessDeniedException.class, () -> tenantApi.tenants(admin));
        });
        assertTrue(original.getAuthorities().contains(PlatformRole.BIZ_ADMIN.authority()));
    }

    @Test
    void membershipDoesNotPreserveRevokedBusinessAdministration() throws Exception {
        accounts.seedBusiness(1, "alpha", "business-test");
        var session = login("alpha.localhost");
        var principal = (AccountPrincipal) session.getPrincipal();
        accounts.addMembership(1, principal.userId());
        assertEquals(1, tenantApi.tenants(principal).size());

        accounts.jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = ?")
                .param(principal.userId())
                .update();
        assertTrue(accounts.allowed(session, "alpha.localhost"));
        assertTrue(accounts.access.profile(principal, "alpha.localhost")
                .orElseThrow()
                .platformRoles()
                .isEmpty());

        var filter = new EntryRoleFilter(ignored -> true, accounts.access);
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            assertThrows(AccessDeniedException.class, () -> tenantApi.tenants(principal));
        });

        login("alpha.localhost");
        assertThrows(AccessDeniedException.class, () -> tenantApi.tenants(principal));
        assertThrows(AccessDeniedException.class,
                () -> tenantApi.createTenant(new TenantManagement.CreateTenant("Other", null),
                        principal));
    }

    private Authentication login(String host) {
        request.setServerName(host);
        var session = accounts.login(host);
        SecurityContextHolder.getContext().setAuthentication(session);
        return session;
    }
}
