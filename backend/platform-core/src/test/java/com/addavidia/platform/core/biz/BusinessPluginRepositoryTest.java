package com.addavidia.platform.core.biz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.UUID;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class BusinessPluginRepositoryTest {
    @Test
    void ordersEnabledPluginsIndependentlyForEachBusiness() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = JdbcClient.create(db);

        jdbc.sql("CREATE TABLE biz_domain (id BIGINT PRIMARY KEY)").update();
        jdbc.sql("INSERT INTO biz_domain VALUES (1), (2)").update();
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V4__business_plugins.sql"))
                .execute(db);

        var plugins = new BusinessPluginRepository(jdbc);
        assertEquals(List.of(), plugins.enabledSlugs(1));

        jdbc.sql("""
                INSERT INTO biz_plugin (biz_id, plugin_slug, enabled, display_order) VALUES
                    (1, 'sales', TRUE, 20), (1, 'charts', TRUE, 20),
                    (1, 'reports', TRUE, 10), (1, 'extra', FALSE, 0),
                    (2, 'sales', TRUE, 10), (2, 'reports', TRUE, 20)
                """).update();

        assertEquals(List.of("reports", "charts", "sales"), plugins.enabledSlugs(1));
        assertEquals(List.of("sales", "reports"), plugins.enabledSlugs(2));

        assertThrows(DuplicateKeyException.class,
                () -> jdbc.sql("INSERT INTO biz_plugin VALUES (1, 'sales', FALSE, 99, 0)")
                        .update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO biz_plugin VALUES (3, 'sales', TRUE, 1, 0)")
                        .update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO biz_plugin VALUES (1, 'invalid', TRUE, -1, 0)")
                        .update());
    }
}
