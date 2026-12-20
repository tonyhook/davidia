package com.addavidia.platform.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.UUID;

import com.addavidia.platform.sample.FixturePlugin;
import org.flywaydb.core.Flyway;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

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

    @Test
    void runsOnlyInstalledPluginsAfterCoreWithIndependentHistories() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        var core = Flyway.configure()
                .dataSource(db)
                .locations("classpath:db/migration/test_core")
                .table("flyway_history_core")
                .load();
        var jdbc = JdbcClient.create(db);

        configuration.migrationStrategy(new PluginRegistry(List.of())).migrate(core);
        assertEquals(0,
                jdbc.sql("SELECT COUNT(*) FROM sample_data").query(Integer.class).single());

        var charts = new FixturePlugin(
                new PluginDescriptor("test-charts", "Charts", "1"),
                List.of());
        var strategy = configuration.migrationStrategy(new PluginRegistry(List.of(charts)));
        strategy.migrate(core);
        strategy.migrate(core);

        assertEquals(1,
                jdbc.sql("SELECT COUNT(*) FROM sample_data").query(Integer.class).single());
        assertEquals(1,
                jdbc.sql(
                        "SELECT COUNT(*) FROM \"flyway_history_test_charts\" WHERE \"version\" = '1'")
                        .query(Integer.class)
                        .single());
    }
}
