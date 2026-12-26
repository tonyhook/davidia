package cc.tonyhook.davidia.core.entry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import cc.tonyhook.davidia.core.error.InvalidInputException;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

class EntryResolverTest {
    @Test
    void validatesAndNormalizesHostNamesBeforeRegistration() {
        assertEquals("example.test", EntryResolver.validateHost(" Example.Test. "));
        assertEquals("localhost", EntryResolver.validateHost("localhost"));

        String longest = ("a".repeat(63) + ".").repeat(3) + "b".repeat(61);
        assertEquals(longest, EntryResolver.validateHost(longest));
        assertThrows(InvalidInputException.class, () -> EntryResolver.validateHost(null));
        for (String host : List.of("", "a..test", "a.test:80", "a".repeat(64), longest + "b")) {
            assertThrows(InvalidInputException.class, () -> EntryResolver.validateHost(host));
        }
    }

    @Test
    void recognizesOnlyConfiguredCoreAndEnabledBusinessHosts() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:entry;DB_CLOSE_DELAY=-1");
        var jdbc = JdbcClient.create(db);

        EntryFixtures.seedEntries(jdbc, "example.test", "disabled.test");
        var entries = EntryFixtures.resolver(jdbc, "CORE.test.", "alpha", "beta");

        assertEquals(Optional.of(new Entry.Core(1, "core.test", 17)),
                entries.resolve("Core.Test"));

        jdbc.sql(
                "CREATE TABLE biz_domain(id BIGINT, plugin_slug VARCHAR, name VARCHAR, enabled BOOLEAN)")
                .update();
        jdbc.sql("""
                INSERT INTO biz_domain VALUES
                    (1, 'alpha', 'Example', TRUE),
                    (2, 'beta', 'Disabled', FALSE)
                """).update();

        assertEquals(
                Optional.of(new Entry.Business(2, "example.test", 18, 1, "alpha", "Example")),
                entries.resolve("EXAMPLE.test."));
        assertEquals(Optional.empty(),
                EntryFixtures.resolver(jdbc, "core.test").resolve("example.test"));
        assertEquals(Optional.empty(), entries.resolve("disabled.test"));
        assertEquals(Optional.empty(), entries.resolve("unknown.test"));
    }
}
