package com.addavidia.platform.core.biz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.addavidia.platform.core.auth.AccountProvisioner;
import com.addavidia.platform.core.auth.BusinessFixtures;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.StaleVersionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.EnableTransactionManagement;

class BusinessDomainManagementTest {
    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @EnableTransactionManagement
    static class Security {
    }

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final BusinessFixtures accounts = new BusinessFixtures();
    private BusinessDomainController api;

    @BeforeEach
    void setup() {
        accounts.register(context);
        context.register(Security.class);
        context.scan(BusinessDomainController.class.getPackageName());
        context.refresh();

        api = context.getBean(BusinessDomainController.class);
        accounts.global();
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void failedGrantRollsBackDomainAndAccount() {
        var jdbc = context.getBean(JdbcClient.class);
        jdbc.sql("ALTER TABLE platform_role_grant ADD CHECK (role_code <> 'BIZ_ADMIN')")
                .update();

        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> create("alpha", "alpha.localhost"));

        assertTrue(api.domains().isEmpty());
        assertEquals(0,
                jdbc.sql("SELECT COUNT(*) FROM platform_entry WHERE host IS NOT NULL")
                        .query(Integer.class)
                        .single());
        assertEquals(0,
                jdbc.sql("SELECT COUNT(*) FROM iam_namespace WHERE biz_id IS NOT NULL")
                        .query(Integer.class)
                        .single());
        assertEquals(0,
                jdbc.sql("SELECT COUNT(*) FROM iam_user").query(Integer.class).single());
    }

    @Test
    void businessAdministratorsCannotManageDomainsEvenWithAnAdditionalGlobalRole() {
        var domain = create("alpha", "Alpha.localhost");
        assertEquals("alpha.localhost", domain.host());

        SecurityContextHolder.getContext().setAuthentication(accounts.login(domain.host()));
        assertThrows(AccessDeniedException.class, api::domains);

        context.getBean(JdbcClient.class)
                .sql("""
                        INSERT INTO platform_role_grant
                        SELECT u.id, 'GLOBAL_ADMIN'
                        FROM iam_user u JOIN iam_namespace n ON n.id = u.namespace_id
                        WHERE n.biz_id = ?
                        """)
                .param(domain.id())
                .update();

        var session = accounts.login(domain.host());
        assertTrue(session.getAuthorities()
                .contains(new SimpleGrantedAuthority("ROLE_GLOBAL_ADMIN")));

        SecurityContextHolder.getContext().setAuthentication(session);
        assertThrows(AccessDeniedException.class, api::domains);
    }

    @Test
    void domainManagementUsesOnlyThePrimaryEntry() {
        var domain = create("alpha", "alpha.localhost");
        long secondary = accounts.addEntry(domain.id(), "sony.localhost");
        var provisioner = context.getBean(AccountProvisioner.class);
        assertThrows(IllegalArgumentException.class,
                () -> provisioner.createBusinessAdmin(secondary, "admin", "business-test"));

        assertEquals(1, api.domains().size());
        assertEquals(domain.host(), api.domains().getFirst().host());
        api.update(domain.id(),
                new BusinessDomain.Edit(
                        "Alpha",
                        "new.localhost",
                        null,
                        true,
                        domain.version()));
        assertEquals("new.localhost", api.domains().getFirst().host());
        assertEquals("sony.localhost",
                context.getBean(JdbcClient.class)
                        .sql("SELECT host FROM platform_entry WHERE namespace_id = ?")
                        .param(secondary)
                        .query(String.class)
                        .single());
    }

    @Test
    void staleEditCannotRestoreTheHostOrReenableTheDomain() {
        var domain = create("alpha", "alpha.localhost");
        var updated = api.update(domain.id(),
                new BusinessDomain.Edit(
                        "Alpha",
                        "new.localhost",
                        null,
                        false,
                        domain.version()));
        assertEquals(domain.version() + 1, updated.version());
        assertThrows(StaleVersionException.class,
                () -> api.update(domain.id(),
                        new BusinessDomain.Edit(
                                "Old",
                                domain.host(),
                                "edit",
                                true,
                                domain.version())));
        assertEquals(updated, api.domain(domain.id()));
    }

    @Test
    void sessionFollowsTheEnabledBusinessAndItsCurrentHost() {
        var domain = create("alpha", "alpha.localhost");
        var original = accounts.login(domain.host());
        assertTrue(accounts.allowed(original, domain.host()));

        accounts.global();
        api.update(domain.id(),
                new BusinessDomain.Edit("Alpha", domain.host(), null, false, domain.version()));
        assertFalse(accounts.canLogin(domain.host()));
        assertFalse(accounts.allowed(original, domain.host()));

        api.update(domain.id(),
                new BusinessDomain.Edit("Alpha", domain.host(), null, true, 1L));
        assertTrue(accounts.allowed(original, domain.host()));

        api.update(domain.id(),
                new BusinessDomain.Edit("Alpha", "new.localhost", null, true, 2L));
        assertFalse(accounts.canLogin(domain.host()));
        assertFalse(accounts.allowed(original, domain.host()));
        assertTrue(accounts.allowed(original, "new.localhost"));

        api.update(domain.id(),
                new BusinessDomain.Edit("Alpha", domain.host(), null, true, 3L));
        assertTrue(accounts.allowed(original, domain.host()));
        assertFalse(accounts.allowed(original, "new.localhost"));
    }

    @Test
    void unchangedAndRejectedHostsKeepTheOriginalSession() {
        var alpha = create("alpha", "alpha.localhost");
        var beta = create("beta", "beta.localhost");
        var session = accounts.login(alpha.host());

        accounts.global();
        api.update(alpha.id(),
                new BusinessDomain.Edit("Renamed", alpha.host(), null, true, alpha.version()));
        assertTrue(accounts.allowed(session, alpha.host()));

        assertThrows(DuplicateKeyException.class,
                () -> api.update(alpha.id(),
                        new BusinessDomain.Edit("Rejected", beta.host(), null, true, 1L)));
        assertEquals(alpha.host(), api.domain(alpha.id()).host());
        assertTrue(accounts.allowed(session, alpha.host()));
    }

    @Test
    void reservesGlobalHostAndRejectsDuplicateEntrypoints() {
        assertThrows(InvalidInputException.class, () -> create("bad", "LOCALHOST."));

        create("alpha", "alpha.localhost");
        assertThrows(DuplicateKeyException.class, () -> create("beta", "ALPHA.localhost."));
        assertEquals(1, api.domains().size());
    }

    private BusinessDomain create(String code, String host) {
        return api.create(
                new BusinessDomain.Create(code, code, host, null, "admin", "business-test"));
    }
}
