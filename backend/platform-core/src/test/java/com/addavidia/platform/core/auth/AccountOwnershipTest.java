package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class AccountOwnershipTest {
    @Test
    void ownershipDefaultsToTheNamespaceAndRequiresALocalTenant() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = JdbcClient.create(db);
        jdbc.sql("CREATE TABLE iam_user(id BIGINT PRIMARY KEY, namespace_id BIGINT)").update();
        jdbc.sql("""
                CREATE TABLE tenant_info(
                    namespace_id BIGINT, id BIGINT, UNIQUE(namespace_id, id)
                )
                """).update();
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V7__account_ownership.sql"))
                .execute(db);
        jdbc.sql("INSERT INTO tenant_info VALUES (10, 20), (11, 22)").update();
        jdbc.sql("INSERT INTO iam_user(id, namespace_id) VALUES (1, 10)").update();
        assertEquals(1, jdbc.sql("""
                SELECT COUNT(*)
                FROM iam_user
                WHERE owner_tenant_id IS NULL
                """).query(Integer.class).single());
        assertEquals(1,
                jdbc.sql("UPDATE iam_user SET owner_tenant_id = 20 WHERE id = 1").update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("UPDATE iam_user SET owner_tenant_id = 22 WHERE id = 1")
                        .update());
    }
}
