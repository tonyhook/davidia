package cc.tonyhook.davidia.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class MigrationConfigurationTest {
    private final MigrationConfiguration configuration = new MigrationConfiguration();

    @Test
    void configuresCoreLocationAndHistoryTable() {
        var core = Flyway.configure();
        configuration.coreMigrations().customize(core);

        assertEquals("flyway_history_core", core.getTable());
        assertEquals(1, core.getLocations().length);
        assertEquals("classpath:db/migration/core", core.getLocations()[0].getDescriptor());
    }
}
