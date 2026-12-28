package cc.tonyhook.davidia.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.client.ClientEntries.CreateEntry;
import cc.tonyhook.davidia.core.client.ClientEntries.EditEntry;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.EnableTransactionManagement;

class ClientEntriesTest {
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    @EnableMethodSecurity
    static class Security {
    }

    private final BusinessFixtures accounts = new BusinessFixtures();
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private ClientEntryController api;

    @BeforeEach
    void setup() {
        accounts.register(context);
        context.register(Security.class, ClientEntries.class, ClientEntryController.class);
        context.refresh();
        api = context.getBean(ClientEntryController.class);

        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");
        login("alpha.localhost");
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void sharesConsoleHostAndReservesDisabledConsumerHostsAcrossDomains() {
        var entry = api.create(new CreateEntry(" Alpha.Localhost. "), 1L);
        assertEquals("alpha.localhost", entry.host());

        var disabled = api.update(entry.id(), new EditEntry(entry.host(), false, 0L), 1L);
        assertEquals(List.of(disabled), api.list(1L));
        assertTrue(accounts.canLogin("alpha.localhost"));

        login("beta.localhost");
        assertTrue(api.list(2L).isEmpty());
        assertThrows(ResourceConflictException.class,
                () -> api.create(new CreateEntry("ALPHA.localhost"), 2L));
        assertThrows(ResourceNotFoundException.class,
                () -> api.update(entry.id(), new EditEntry("new.test", true, 1L), 2L));
    }

    @Test
    void rejectsConflictsAndStaleEditsWithoutOverwritingTheCurrentEntry() {
        var first = api.create(new CreateEntry("a.test"), 1L);
        var second = api.create(new CreateEntry("b.test"), 1L);
        assertThrows(ResourceConflictException.class,
                () -> api.update(second.id(), new EditEntry("A.test.", false, 0L), 1L));

        var edit = new EditEntry(" C.Test. ", true, 0L);
        var updated = api.update(second.id(), edit, 1L);
        assertEquals("c.test", updated.host());
        assertEquals(1, updated.version());
        assertThrows(StaleVersionException.class, () -> api.update(second.id(), edit, 1L));
        assertEquals(List.of(first, updated), api.list(1L));
    }

    @Test
    void rejectsUrlsPortsAndMalformedLabels() {
        for (String host : List.of("",
                "https://a.test",
                "a.test:443",
                "a..test",
                "-a.test",
                "a.test/path",
                "a".repeat(64))) {
            assertThrows(InvalidInputException.class,
                    () -> api.create(new CreateEntry(host), 1L));
        }

        assertTrue(api.list(1L).isEmpty());
    }

    @Test
    void requiresAnAdministratorOfTheCurrentBusiness() {
        assertThrows(AccessDeniedException.class, () -> api.list(2L));
        accounts.global();
        assertThrows(AccessDeniedException.class,
                () -> api.create(new CreateEntry("a.test"), 1L));
    }

    private void login(String host) {
        SecurityContextHolder.getContext().setAuthentication(accounts.login(host));
    }
}
