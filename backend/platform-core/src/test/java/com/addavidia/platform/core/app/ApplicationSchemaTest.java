package com.addavidia.platform.core.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class ApplicationSchemaTest {
    @Test
    void enforcesOwnershipAndNameScopes() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = JdbcClient.create(db);
        jdbc.sql("CREATE TABLE tenant_info (id BIGINT PRIMARY KEY)").update();
        jdbc.sql("INSERT INTO tenant_info VALUES (1), (2)").update();
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V9__tenant_applications.sql"))
                .execute(db);

        jdbc.sql("INSERT INTO tenant_app (tenant_id, name) VALUES (1,'A'), (2,'A')").update();
        assertThrows(DuplicateKeyException.class,
                () -> jdbc.sql("INSERT INTO tenant_app (tenant_id, name) VALUES (1,'A')")
                        .update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_app (tenant_id, name) VALUES (3,'A')")
                        .update());

        String insert = "INSERT INTO app_client (app_id, client_type, name) VALUES ";
        jdbc.sql(insert + "(1,'MINI','A'), (1,'MINI','B'), (1,'SERVICE','A'), (2,'MINI','A')")
                .update();
        assertEquals(4,
                jdbc.sql(
                        "SELECT COUNT(*) FROM app_client WHERE enabled AND session_version = 0")
                        .query(Integer.class)
                        .single());
        assertThrows(DuplicateKeyException.class,
                () -> jdbc.sql(insert + "(1,'MINI','A')").update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql(insert + "(3,'MINI','A')").update());

        jdbc.sql("INSERT INTO wechat_client VALUES (1,'wxA',X'01')").update();
        assertThrows(DuplicateKeyException.class,
                () -> jdbc.sql("INSERT INTO wechat_client VALUES (4,'wxA',X'02')").update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO wechat_client VALUES (9,'wxB',X'03')").update());
    }
}
