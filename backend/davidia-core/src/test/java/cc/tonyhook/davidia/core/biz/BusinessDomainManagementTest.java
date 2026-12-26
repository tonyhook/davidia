package cc.tonyhook.davidia.core.biz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cc.tonyhook.davidia.core.auth.AccountProvisioner;
import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.biz.BusinessDomain.CreateBusinessDomain;
import cc.tonyhook.davidia.core.biz.BusinessDomain.EditBusinessDomain;
import cc.tonyhook.davidia.core.entry.EntryFixtures;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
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
        context.registerBean(PluginRegistry.class,
                () -> EntryFixtures.plugins("beta", "alpha"));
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
    void eachInstalledPluginCanBeProvisionedOnlyOnce() {
        assertEquals("alpha", api.plugins().getFirst().slug());
        assertTrue(api.domains().isEmpty());
        assertThrows(InvalidInputException.class, () -> create("unknown", "unknown.localhost"));

        var first = create("alpha", "first.localhost");
        api.update(first.id(),
                new EditBusinessDomain("Renamed", first.host(), null, false, first.version()));

        assertEquals("alpha", api.domain(first.id()).pluginSlug());
        assertThrows(DuplicateKeyException.class, () -> create("alpha", "second.localhost"));
        assertEquals("beta", create("beta", "second.localhost").pluginSlug());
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
        assertThrows(AccessDeniedException.class, api::plugins);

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
                new EditBusinessDomain(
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
                new EditBusinessDomain(
                        "Alpha",
                        "new.localhost",
                        null,
                        false,
                        domain.version()));
        assertEquals(domain.version() + 1, updated.version());

        assertThrows(StaleVersionException.class,
                () -> api.update(domain.id(),
                        new EditBusinessDomain(
                                "Old",
                                domain.host(),
                                "edit",
                                true,
                                domain.version())));

        assertEquals(updated, api.domain(domain.id()));
    }

    @Test
    void reactivationRequiresFreshLoginAndHostChangesPreserveThatLogin() {
        var domain = create("alpha", "alpha.localhost");
        var original = accounts.login(domain.host());
        assertTrue(accounts.allowed(original, domain.host()));

        accounts.global();
        api.update(domain.id(),
                new EditBusinessDomain("Alpha", domain.host(), null, false, domain.version()));
        assertFalse(accounts.canLogin(domain.host()));
        assertFalse(accounts.allowed(original, domain.host()));

        api.update(domain.id(),
                new EditBusinessDomain("Alpha", domain.host(), null, true, 1L));
        assertFalse(accounts.allowed(original, domain.host()));
        var fresh = accounts.login(domain.host());
        assertTrue(accounts.allowed(fresh, domain.host()));

        api.update(domain.id(),
                new EditBusinessDomain("Alpha", "new.localhost", null, true, 2L));
        assertFalse(accounts.canLogin(domain.host()));
        assertFalse(accounts.allowed(fresh, domain.host()));
        assertTrue(accounts.allowed(fresh, "new.localhost"));

        api.update(domain.id(),
                new EditBusinessDomain("Alpha", domain.host(), null, true, 3L));
        assertTrue(accounts.allowed(fresh, domain.host()));
        assertFalse(accounts.allowed(fresh, "new.localhost"));
    }

    @Test
    void suspensionRevokesIdleSessionsOnlyInThatDomain() {
        var jdbc = context.getBean(JdbcClient.class);
        var alpha = create("alpha", "alpha.localhost");
        var beta = create("beta", "beta.localhost");
        var revoked = accounts.login(alpha.host());
        var unaffected = accounts.login(beta.host());

        accounts.global();
        api.update(alpha.id(), new EditBusinessDomain("Alpha", alpha.host(), null, false, 0L));
        api.update(alpha.id(), new EditBusinessDomain("Alpha", alpha.host(), null, true, 1L));

        assertEquals(1L,
                jdbc.sql("SELECT session_version FROM biz_domain WHERE id = ?")
                        .param(alpha.id())
                        .query(Long.class)
                        .single());
        assertEquals(0L,
                jdbc.sql("SELECT SUM(session_version) FROM iam_user")
                        .query(Long.class)
                        .single());
        assertFalse(accounts.allowed(revoked, alpha.host()));
        assertTrue(accounts.allowed(unaffected, beta.host()));
    }

    @Test
    void unchangedAndRejectedHostsKeepTheOriginalSession() {
        var alpha = create("alpha", "alpha.localhost");
        var beta = create("beta", "beta.localhost");
        var session = accounts.login(alpha.host());

        accounts.global();
        api.update(alpha.id(),
                new EditBusinessDomain("Renamed", alpha.host(), null, true, alpha.version()));
        assertTrue(accounts.allowed(session, alpha.host()));

        assertThrows(DuplicateKeyException.class,
                () -> api.update(alpha.id(),
                        new EditBusinessDomain("Rejected", beta.host(), null, true, 1L)));
        assertEquals(alpha.host(), api.domain(alpha.id()).host());
        assertTrue(accounts.allowed(session, alpha.host()));
    }

    @Test
    void reservesGlobalHostAndRejectsDuplicateEntrypoints() {
        assertThrows(InvalidInputException.class, () -> create("alpha", "LOCALHOST."));

        create("alpha", "alpha.localhost");
        assertThrows(DuplicateKeyException.class, () -> create("beta", "ALPHA.localhost."));
        assertEquals(1, api.domains().size());
    }

    private BusinessDomain create(String pluginSlug, String host) {
        return api.create(
                new CreateBusinessDomain(
                        pluginSlug,
                        pluginSlug,
                        host,
                        null,
                        "admin",
                        "business-test"));
    }
}
