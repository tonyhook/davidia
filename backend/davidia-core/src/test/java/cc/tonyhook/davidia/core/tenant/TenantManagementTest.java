package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.tenant.TenantManagement.CreateEntry;
import cc.tonyhook.davidia.core.tenant.TenantManagement.CreateTenant;
import cc.tonyhook.davidia.core.tenant.TenantManagement.EditEntry;
import cc.tonyhook.davidia.core.tenant.TenantManagement.EditTenant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.EnableTransactionManagement;

class TenantManagementTest {
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    @EnableMethodSecurity
    static class Security {
    }

    private final BusinessFixtures accounts = new BusinessFixtures();
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private JdbcClient jdbc;
    private TenantManagementController api;
    private long namespace;

    @BeforeEach
    void setup() {
        accounts.register(context);
        context.register(Security.class,
                TenantRepository.class,
                TenantManagementService.class,
                TenantManagementController.class);
        context.refresh();

        jdbc = context.getBean(JdbcClient.class);
        api = context.getBean(TenantManagementController.class);
        namespace = accounts.seedBusiness(1, "alpha", "business-test");
        SecurityContextHolder.getContext().setAuthentication(accounts.login("alpha.localhost"));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void firstAdministratorBelongsOnlyToTheNewTenant() {
        var tenant = api.createTenant(create(namespace, "teacher"), 1L);

        assertEquals(tenant.id(), jdbc.sql("""
                SELECT u.owner_tenant_id FROM iam_user u
                JOIN tenant_member m ON m.user_id = u.id AND m.tenant_id = u.owner_tenant_id
                JOIN tenant_platform_role_grant g ON g.member_id = m.id
                WHERE g.role_code = 'TENANT_ADMIN' AND u.username = 'teacher'
                """).query(Long.class).single());
        assertEquals(1,
                jdbc.sql("SELECT COUNT(*) FROM tenant_member").query(Integer.class).single());
        assertEquals(1, api.candidates(1L, namespace).size());

        long teacher = jdbc.sql("SELECT id FROM iam_user WHERE username = 'teacher'")
                .query(Long.class)
                .single();
        assertThrows(InvalidInputException.class, () -> api.createTenant(appoint(teacher), 1L));
        assertEquals(1, api.tenants(1L).size());
    }

    @Test
    void existingDomainAccountCanAdministerTwoTenantsWithoutChangingItsCredentials() {
        long userId = api.candidates(1L, namespace).getFirst().id();
        api.createTenant(appoint(userId), 1L);
        api.createTenant(new CreateTenant("Second", namespace, null, null, userId), 1L);

        assertEquals(2,
                jdbc.sql("SELECT COUNT(*) FROM tenant_member WHERE user_id = ?")
                        .param(userId)
                        .query(Integer.class)
                        .single());
        assertTrue(accounts.login("alpha.localhost").isAuthenticated());
        assertThrows(InvalidInputException.class,
                () -> api.createTenant(
                        new CreateTenant("Third", namespace, "other", "password-test", userId),
                        1L));

        jdbc.sql("UPDATE iam_user SET enabled = FALSE WHERE id = ?").param(userId).update();
        assertTrue(api.candidates(1L, namespace).isEmpty());
        assertThrows(InvalidInputException.class, () -> api.createTenant(appoint(userId), 1L));
    }

    @Test
    void accountsAndCandidatesStayInTheSelectedNamespace() {
        var entry = api.createEntry(new CreateEntry(" School.LOCALHOST. "), 1L);
        long second = entry.namespaceId();
        assertEquals("school.localhost", entry.host());
        assertFalse(entry.primaryEntry());
        assertEquals(entry, api.entries(1L).getLast());
        assertTrue(api.tenants(1L).isEmpty());
        long userId = api.candidates(1L, namespace).getFirst().id();

        assertThrows(InvalidInputException.class,
                () -> api.createTenant(create(null, "admin"), 1L));
        assertThrows(InvalidInputException.class,
                () -> api.createTenant(
                        new CreateTenant("School", second, null, null, userId),
                        1L));
        assertThrows(ResourceConflictException.class,
                () -> api.createTenant(create(namespace, "admin"), 1L));

        var tenant = api.createTenant(create(second, "admin"), 1L);
        assertEquals("school.localhost", tenant.host());
        assertTrue(api.candidates(1L, second).isEmpty());
        var member = accounts.login(tenant.host());
        assertTrue(member.getAuthorities()
                .stream()
                .noneMatch(authority -> authority.getAuthority().startsWith("ROLE_")));

        assertFalse(accounts.allowed(member, "alpha.localhost"));
        SecurityContextHolder.getContext().setAuthentication(member);
        assertThrows(AccessDeniedException.class,
                () -> api.createEntry(new CreateEntry("other.localhost"), 1L));
        assertThrows(AccessDeniedException.class, () -> api.tenants(1L));
        accounts.global();
        assertThrows(AccessDeniedException.class, () -> api.tenants(null));
    }

    @Test
    void invalidAndOccupiedHostsLeaveNoExtraNamespaces() {
        assertThrows(InvalidInputException.class,
                () -> api.createEntry(new CreateEntry("LOCALHOST."), 1L));
        assertThrows(InvalidInputException.class,
                () -> api.createEntry(new CreateEntry("bad..host"), 1L));
        assertThrows(ResourceConflictException.class,
                () -> api.createEntry(new CreateEntry("ALPHA.localhost"), 1L));
        assertEquals(1,
                jdbc.sql("SELECT COUNT(*) FROM iam_namespace WHERE biz_id = 1")
                        .query(Integer.class)
                        .single());
    }

    @Test
    void onlyTheOwningDomainCanRenameAnAdditionalEntry() {
        var entry = api.createEntry(new CreateEntry("school.localhost"), 1L);
        long id = entry.namespaceId();
        api.createTenant(create(id, "admin"), 1L);
        var edit = new EditEntry("new.localhost", entry.host());
        assertThrows(ResourceNotFoundException.class, () -> api.editEntry(namespace, edit, 1L));
        assertThrows(ResourceConflictException.class,
                () -> api.editEntry(id, new EditEntry("alpha.localhost", entry.host()), 1L));
        assertEquals(id, api.editEntry(id, edit, 1L).namespaceId());
        assertThrows(StaleVersionException.class, () -> api.editEntry(id, edit, 1L));
        assertFalse(accounts.canLogin(entry.host()));
        assertTrue(accounts.canLogin("new.localhost"));
        assertEquals("new.localhost", api.tenants(1L).getFirst().host());

        accounts.seedBusiness(2, "beta", "business-test");
        SecurityContextHolder.getContext().setAuthentication(accounts.login("beta.localhost"));
        assertThrows(AccessDeniedException.class, () -> api.editEntry(id, edit, 1L));
        assertThrows(ResourceNotFoundException.class, () -> api.editEntry(id, edit, 2L));
    }

    @Test
    void updatesAreVersionedAndScopedToTheBusinessDomain() {
        var tenant = api.createTenant(create(null, "teacher"), 1L);
        var edit = new EditTenant("Renamed", false, tenant.version());
        assertFalse(api.editTenant(tenant.id(), edit, 1L).enabled());
        assertThrows(StaleVersionException.class, () -> api.editTenant(tenant.id(), edit, 1L));

        accounts.seedBusiness(2, "beta", "business-test");
        assertThrows(AccessDeniedException.class, () -> api.tenants(2L));
        SecurityContextHolder.getContext().setAuthentication(accounts.login("beta.localhost"));
        assertTrue(api.tenants(2L).isEmpty());
        assertTrue(api.candidates(2L, namespace).isEmpty());
        assertThrows(InvalidInputException.class,
                () -> api.createTenant(create(namespace, "x"), 2L));
        assertThrows(ResourceNotFoundException.class,
                () -> api.editTenant(tenant.id(), edit, 2L));
    }

    @Test
    void failedGrantRollsBackAllProvisioning() {
        jdbc.sql(
                "ALTER TABLE tenant_platform_role_grant ADD CHECK (role_code <> 'TENANT_ADMIN')")
                .update();
        assertThrows(DataIntegrityViolationException.class,
                () -> api.createTenant(create(null, "teacher"), 1L));

        assertTrue(api.tenants(1L).isEmpty());
        assertEquals(0,
                jdbc.sql("SELECT COUNT(*) FROM tenant_member").query(Integer.class).single());
        assertEquals(0,
                jdbc.sql("SELECT COUNT(*) FROM iam_user WHERE username = 'teacher'")
                        .query(Integer.class)
                        .single());
    }

    private static CreateTenant create(Long namespaceId, String username) {
        return new CreateTenant("School", namespaceId, username, "business-test", null);
    }

    private CreateTenant appoint(long userId) {
        return new CreateTenant("School", namespace, null, null, userId);
    }
}
