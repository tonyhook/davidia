package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.tenant.MembershipService.Change;
import cc.tonyhook.davidia.core.tenant.TenantManagement.AppointAdministrator;
import cc.tonyhook.davidia.core.tenant.TenantManagement.CreateTenant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

class MembershipTest {
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private MembershipService service;
    private JdbcClient jdbc;
    private long tenant;
    private Workspaces.Scope scope;
    private long teacher;
    private long operator;

    @BeforeEach
    void setup() {
        var fixtures = new BusinessFixtures();
        fixtures.register(context);
        context.register(TenantManagementTest.Security.class,
                TenantRepository.class,
                TenantManagementService.class,
                MemberRepository.class,
                MembershipService.class,
                MembershipController.class);
        context.refresh();

        jdbc = context.getBean(JdbcClient.class);
        service = context.getBean(MembershipService.class);
        long namespace = fixtures.seedBusiness(1, "alpha", "business-test");
        var tenants = context.getBean(TenantManagementService.class);
        operator = tenants.candidates(1, namespace).getFirst().id();
        tenant = tenants
                .create(1,
                        new CreateTenant("School", namespace, "teacher", "business-test", null))
                .id();
        teacher = jdbc.sql("SELECT id FROM iam_user WHERE username = 'teacher'")
                .query(Long.class)
                .single();
        scope = new Workspaces(jdbc).requireScope(teacher, tenant);
        SecurityContextHolder.getContext().setAuthentication(fixtures.login("alpha.localhost"));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void tenantAccountsBecomeOrdinaryMembersImmediately() {
        service.create(scope, teacher, new CreateAccount("editor", "business-test"));
        var member = service.list(scope, teacher)
                .stream()
                .filter(m -> m.username().equals("editor"))
                .findFirst()
                .orElseThrow();

        assertTrue(member.tenantOwned());
        assertFalse(member.administrator());
        assertThrows(ResourceConflictException.class,
                () -> service
                        .create(scope, teacher, new CreateAccount("admin", "business-test")));
        assertEquals(2, service.list(scope, teacher).size());
    }

    @Test
    void staleWorkspaceCannotReadOrWriteAfterReactivation() {
        var tenants = context.getBean(TenantManagementService.class);
        tenants.update(1, tenant, new TenantManagement.EditTenant("School", false, 0L));
        tenants.update(1, tenant, new TenantManagement.EditTenant("School", true, 1L));

        assertThrows(AccessDeniedException.class, () -> service.list(scope, teacher));
        assertThrows(AccessDeniedException.class,
                () -> service
                        .create(scope, teacher, new CreateAccount("editor", "business-test")));
        var fresh = new Workspaces(jdbc).requireScope(teacher, tenant);
        assertEquals(1, service.list(fresh, teacher).size());

        jdbc.sql(
                "UPDATE tenant_member SET enabled = FALSE, session_version = session_version + 1")
                .update();
        jdbc.sql("UPDATE tenant_member SET enabled = TRUE").update();
        assertThrows(AccessDeniedException.class, () -> service.list(fresh, teacher));
    }

    @Test
    void businessAuthorityCannotSubstituteForTheSelectedMembership() {
        var api = context.getBean(MembershipController.class);
        assertThrows(AccessDeniedException.class, () -> api.members(null, tenant, operator));
        assertThrows(AccessDeniedException.class, () -> api.members(scope, tenant, operator));
        assertThrows(AccessDeniedException.class,
                () -> api.members(scope, tenant + 1, teacher));
    }

    @Test
    void lastAdministratorIsProtectedAndSuspensionInvalidatesOnlyTheTargetScope() {
        long self = scope.memberId();
        assertThrows(ResourceConflictException.class,
                () -> service.change(scope, teacher, self, Change.REVOKE));
        assertThrows(ResourceConflictException.class,
                () -> service.change(scope, teacher, self, Change.SUSPEND));

        service.create(scope, teacher, new CreateAccount("second", "business-test"));
        long user = jdbc.sql("SELECT id FROM iam_user WHERE username = 'second'")
                .query(Long.class)
                .single();
        var second = new Workspaces(jdbc).requireScope(user, tenant);
        service.change(scope, teacher, second.memberId(), Change.APPOINT);
        assertTrue(service.change(second, user, second.memberId(), Change.REVOKE));
        assertThrows(AccessDeniedException.class, () -> service.list(second, user));

        service.change(scope, teacher, second.memberId(), Change.APPOINT);
        service.change(scope, teacher, second.memberId(), Change.SUSPEND);
        assertThrows(ResourceConflictException.class,
                () -> service.change(scope, teacher, self, Change.REVOKE));
        service.change(scope, teacher, second.memberId(), Change.RESTORE);
        assertThrows(AccessDeniedException.class, () -> service.list(second, user));
        assertEquals(2,
                service.list(new Workspaces(jdbc).requireScope(user, tenant), user).size());
    }

    @Test
    void recoveryRequiresVacancyAndReusesAnActiveMembership() {
        var management = context.getBean(TenantManagementService.class);
        var candidate = new AppointAdministrator(operator, null, null);
        assertThrows(ResourceConflictException.class,
                () -> management.recover(1, tenant, candidate));
        var repository = context.getBean(TenantRepository.class);
        var namespace = management.list(1).getFirst().namespaceId();
        long member = repository.insertMember(namespace, tenant, operator);

        jdbc.sql("UPDATE iam_user SET enabled = FALSE WHERE id = ?").param(teacher).update();
        assertEquals(0, management.list(1).getFirst().activeAdministrators());
        jdbc.sql("UPDATE tenant_member SET enabled = FALSE WHERE id = ?")
                .param(member)
                .update();
        assertThrows(ResourceConflictException.class,
                () -> management.recover(1, tenant, candidate));
        jdbc.sql("UPDATE tenant_member SET enabled = TRUE WHERE id = ?").param(member).update();
        assertEquals(1, management.recover(1, tenant, candidate).activeAdministrators());
        assertThrows(ResourceConflictException.class,
                () -> management.recover(1, tenant, candidate));
        assertEquals(member, new Workspaces(jdbc).requireScope(operator, tenant).memberId());
    }
}
