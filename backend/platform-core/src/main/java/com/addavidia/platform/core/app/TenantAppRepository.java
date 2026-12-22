package com.addavidia.platform.core.app;

import java.util.List;

import com.addavidia.platform.core.auth.TenantScope;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class TenantAppRepository {
    private static final String APPS = """
            SELECT a.id, a.name, a.enabled, a.version,
                   (SELECT COUNT(*) FROM app_client c WHERE c.app_id = a.id) AS client_count
            FROM tenant_app a
            JOIN tenant_info t ON t.id = a.tenant_id
            JOIN iam_namespace n ON n.id = t.namespace_id
            WHERE n.biz_id = ? AND t.id = ?
            """;

    private final JdbcClient jdbc;

    TenantAppRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<TenantApp> findAll(TenantScope scope) {
        return jdbc.sql(APPS + " ORDER BY a.id")
                .params(scope.bizId(), scope.tenantId())
                .query(TenantApp.class)
                .list();
    }

    Optional<TenantApp> findById(TenantScope scope, long id) {
        return jdbc.sql(APPS + " AND a.id = ?")
                .params(scope.bizId(), scope.tenantId(), id)
                .query(TenantApp.class)
                .optional();
    }

    OptionalLong insert(TenantScope scope, String name) {
        var keys = new GeneratedKeyHolder();
        int count = jdbc.sql("""
                INSERT INTO tenant_app (tenant_id, name)
                SELECT t.id, ? FROM tenant_info t
                JOIN iam_namespace n ON n.id = t.namespace_id
                WHERE n.biz_id = ? AND t.id = ?
                """).params(name, scope.bizId(), scope.tenantId()).update(keys, "id");
        if (count == 0) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(keys.getKey().longValue());
    }

    boolean update(TenantScope scope, long id, String name, boolean enabled, long version) {
        return jdbc.sql(
                """
                        UPDATE tenant_app
                        SET version = version + 1,
                            session_version = session_version + CASE WHEN enabled AND NOT ? THEN 1 ELSE 0 END,
                            name = ?, enabled = ?
                        WHERE id = ? AND version = ? AND tenant_id = ? AND tenant_id IN (
                            SELECT t.id FROM tenant_info t JOIN iam_namespace n ON n.id = t.namespace_id
                            WHERE n.biz_id = ?
                        )
                        """)
                .params(enabled, name, enabled, id, version, scope.tenantId(), scope.bizId())
                .update() == 1;
    }
}
