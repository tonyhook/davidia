package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cc.tonyhook.davidia.core.auth.AccountProvisioner;
import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.tenant.BusinessAccounts.ChangeAccountStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.EnableTransactionManagement;

class BusinessAccountTest {
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    @EnableMethodSecurity
    static class Security {
    }

    private final BusinessFixtures accounts = new BusinessFixtures();
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private JdbcClient jdbc;
    private BusinessAccountController api;
    private long namespace;

    @BeforeEach
    void setup() {
        accounts.register(context);
        context.register(Security.class,
                TenantRepository.class,
                BusinessAccounts.class,
                BusinessAccountController.class);
        context.refresh();

        jdbc = context.getBean(JdbcClient.class);
        api = context.getBean(BusinessAccountController.class);
        namespace = accounts.seedBusiness(1, "alpha", "business-test");
        SecurityContextHolder.getContext().setAuthentication(accounts.login("alpha.localhost"));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void businessAccountsStartWithoutRolesOrMemberships() {
        var input = new CreateAccount("operator", "business-test");
        api.create(1L, namespace, input);
        assertEquals(2, api.list(1L).size());
        assertEquals(0,
                jdbc.sql("SELECT COUNT(*) FROM tenant_member").query(Integer.class).single());
        assertEquals(1,
                jdbc.sql("SELECT COUNT(*) FROM platform_role_grant")
                        .query(Integer.class)
                        .single());

        assertThrows(ResourceConflictException.class,
                () -> api.create(1L, namespace, input));
        long other = accounts.seedBusiness(2, "beta", "business-test");
        assertThrows(InvalidInputException.class, () -> api.create(1L, other, input));
    }

    @Test
    void onlyBusinessAccountsAcrossThisBusinessAreVisible() {
        long other = accounts.seedBusiness(2, "beta", "business-test");
        long secondary = accounts.addEntry(1, "school.localhost");
        api.create(1L, secondary, new CreateAccount("admin", "business-test"));

        jdbc.sql("INSERT INTO tenant_info (namespace_id, name) VALUES (?, 'School')")
                .param(namespace)
                .update();
        long tenant = jdbc.sql("SELECT id FROM tenant_info").query(Long.class).single();
        long owned = context.getBean(AccountProvisioner.class)
                .createTenantAccount(namespace, tenant, "teacher", "business-test");
        var list = api.list(1L);
        assertEquals(2, list.size());
        assertEquals("school.localhost", list.getFirst().host());
        assertFalse(list.getFirst().administrator());
        assertTrue(list.getLast().administrator());

        long admin = list.getLast().id();
        var disable = new ChangeAccountStatus(false, 0L);
        long foreign = jdbc.sql("SELECT id FROM iam_user WHERE namespace_id = ?")
                .param(other)
                .query(Long.class)
                .single();
        assertThrows(ResourceNotFoundException.class,
                () -> api.changeStatus(1L, admin, foreign, disable));
        assertThrows(ResourceNotFoundException.class,
                () -> api.changeStatus(1L, admin, owned, disable));
        assertThrows(AccessDeniedException.class,
                () -> api.changeStatus(1L, admin, admin, disable));
        assertThrows(AccessDeniedException.class, () -> api.list(2L));
    }

    @Test
    void revokingSessionsDoesNotInvalidateAnAccountEdit() {
        long actor = api.list(1L).getFirst().id();
        api.create(1L, namespace, new CreateAccount("operator", "business-test"));
        var user = api.list(1L).getFirst();

        jdbc.sql("UPDATE iam_user SET session_version = 7 WHERE id = ?")
                .param(user.id())
                .update();
        assertEquals(user, api.list(1L).getFirst());

        api.changeStatus(1L,
                actor,
                user.id(),
                new ChangeAccountStatus(false, user.version()));
        var disabled = api.list(1L).getFirst();
        assertEquals(user.version() + 1, disabled.version());
        assertEquals(8L, sessionVersion(user.id()));

        api.changeStatus(1L,
                actor,
                user.id(),
                new ChangeAccountStatus(true, disabled.version()));
        assertEquals(user.version() + 2, api.list(1L).getFirst().version());
        assertEquals(8L, sessionVersion(user.id()));
    }

    private long sessionVersion(long id) {
        return jdbc.sql("SELECT session_version FROM iam_user WHERE id = ?")
                .param(id)
                .query(Long.class)
                .single();
    }

    @Test
    void reactivationNeverRevivesAnOldSession() {
        long actor = api.list(1L).getFirst().id();
        api.create(1L, namespace, new CreateAccount("operator", "business-test"));
        var user = api.list(1L).getFirst();
        long before = sessionVersion(user.id());
        var disable = new ChangeAccountStatus(false, user.version());

        api.changeStatus(1L, actor, user.id(), disable);
        var disabled = api.list(1L).getFirst();
        assertFalse(disabled.enabled());
        assertTrue(disabled.version() > user.version());
        assertThrows(StaleVersionException.class,
                () -> api.changeStatus(1L, actor, user.id(), disable));

        api.changeStatus(1L,
                actor,
                user.id(),
                new ChangeAccountStatus(true, disabled.version()));
        assertTrue(api.list(1L).getFirst().enabled());
        assertEquals(before + 1, sessionVersion(user.id()));
    }
}
