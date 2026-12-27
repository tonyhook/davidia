package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;

class WorkspaceTest {
    @Test
    void onlyActiveMembershipsCanRotateTheSession() {
        var fixtures = new BusinessFixtures();
        try (var context = new AnnotationConfigApplicationContext()) {
            fixtures.register(context);
            context.register(TenantRepository.class,
                    TenantManagementService.class,
                    Workspaces.class);
            context.refresh();

            long namespace = fixtures.seedBusiness(1, "alpha", "business-test");
            var tenants = context.getBean(TenantManagementService.class);
            long user = tenants.candidates(1, namespace).getFirst().id();
            long tenant = tenants.create(1,
                    new TenantManagement.CreateTenant("School", namespace, null, null, user))
                    .id();

            var api = new WorkspaceController(context.getBean(Workspaces.class));
            var request = new MockHttpServletRequest();
            String original = request.getSession().getId();
            assertThrows(AccessDeniedException.class,
                    () -> api.enter(user, tenant + 1, request));
            assertEquals(original, request.getSession().getId());

            // Older sessions stored only the tenant ID and cannot prove continuity.
            request.getSession().setAttribute(WorkspaceController.ACTIVE, tenant);
            assertNull(api.list(user, request).active());
            assertNotEquals(original, request.getSession().getId());

            String personal = request.getSession().getId();
            api.enter(user, tenant, request);
            assertNotEquals(personal, request.getSession().getId());
            assertEquals(tenant, api.list(user, request).active());
            assertTrue(api.list(user, request)
                    .memberships()
                    .getFirst()
                    .administrator());

            String selected = request.getSession().getId();
            var jdbc = context.getBean(JdbcClient.class);
            jdbc.sql("DELETE FROM tenant_platform_role_grant").update();
            var ordinary = api.list(user, request);
            assertEquals(tenant, ordinary.active());
            assertFalse(ordinary.memberships().getFirst().administrator());
            assertEquals(selected, request.getSession().getId());

            assertThrows(ResourceConflictException.class,
                    () -> api.exit(user, tenant + 1, request));
            assertEquals(selected, request.getSession().getId());
            api.exit(user, tenant, request);
            assertNotEquals(selected, request.getSession().getId());
            assertNull(request.getSession().getAttribute(WorkspaceController.ACTIVE));
            assertEquals(1, api.list(user, request).memberships().size());

            api.enter(user, tenant, request);
            String before = request.getSession().getId();
            tenants.update(1, tenant, new TenantManagement.EditTenant("Renamed", true, 0L));
            assertEquals(tenant, api.list(user, request).active());
            assertEquals(before, request.getSession().getId());

            tenants.update(1, tenant, new TenantManagement.EditTenant("Renamed", false, 1L));
            tenants.update(1, tenant, new TenantManagement.EditTenant("Renamed", true, 2L));
            assertNull(api.list(user, request).active());
            assertNotEquals(before, request.getSession().getId());

            api.enter(user, tenant, request);
            jdbc.sql(
                    "UPDATE tenant_member SET enabled = FALSE, session_version = session_version + 1")
                    .update();
            assertNull(api.list(user, request).active());
            assertNull(request.getSession().getAttribute(WorkspaceController.ACTIVE));
            assertThrows(AccessDeniedException.class, () -> api.enter(user, tenant, request));

            long local = tenants.create(1,
                    new TenantManagement.CreateTenant(
                            "Local",
                            namespace,
                            "teacher",
                            "business-test",
                            null))
                    .id();
            long teacher = context.getBean(JdbcClient.class)
                    .sql("SELECT id FROM iam_user WHERE owner_tenant_id = ?")
                    .param(local)
                    .query(Long.class)
                    .single();
            api.enter(teacher, local, request);
            assertThrows(AccessDeniedException.class, () -> api.exit(teacher, local, request));
            assertEquals(local, api.list(teacher, request).active());
        }
    }
}
