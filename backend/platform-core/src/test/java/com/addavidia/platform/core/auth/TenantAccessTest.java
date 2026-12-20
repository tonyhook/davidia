package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

class TenantAccessTest {
    private final BusinessFixtures accounts = new BusinessFixtures();
    private final JdbcClient jdbc = accounts.jdbc;

    @BeforeEach
    void setup() {
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.seedBusiness(2, "beta", "business-test");
        accounts.installTenantAuthorization();

        jdbc.sql("""
                INSERT INTO tenant_info (id, namespace_id, name) VALUES
                    (10, 2, 'First'), (20, 2, 'Second'), (30, 3, 'Third')
                """).update();
        jdbc.sql("""
                INSERT INTO tenant_member (id, tenant_id, user_id, namespace_id) VALUES
                    (101, 10, 1, 2), (201, 20, 1, 2), (301, 30, 2, 3)
                """).update();

        jdbc.sql("""
                INSERT INTO biz_package (id, biz_id, name) VALUES
                    (11, 1, 'Base'), (12, 1, 'Extra'), (13, 2, 'Other')
                """).update();
        jdbc.sql("""
                INSERT INTO tenant_role (id, tenant_id, name) VALUES
                    (31, 10, 'Reader'), (32, 20, 'Reader'), (33, 10, 'Editor')
                """).update();
    }

    @Test
    void rejectsGrantsAcrossDomainsAndTenants() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_package_grant VALUES (1, 10, 13, 2)")
                        .update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_package_grant VALUES (2, 10, 13, 2)")
                        .update());

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_role_grant VALUES (10, 101, 32)").update());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("INSERT INTO tenant_role_grant VALUES (20, 101, 32)").update());
        assertThrows(DuplicateKeyException.class,
                () -> jdbc.sql(
                        "INSERT INTO tenant_role (id, tenant_id, name) VALUES (34, 10, 'Reader')")
                        .update());
    }
}
