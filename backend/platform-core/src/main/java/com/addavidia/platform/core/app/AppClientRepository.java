package com.addavidia.platform.core.app;

import java.util.List;

import com.addavidia.platform.core.auth.TenantScope;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class AppClientRepository {
    private static final String CLIENTS = """
            SELECT c.id, c.name, c.client_type, c.enabled, w.wechat_app_id, c.version
            FROM app_client c
            JOIN tenant_app a ON a.id = c.app_id
            JOIN tenant_info t ON t.id = a.tenant_id
            JOIN iam_namespace n ON n.id = t.namespace_id
            JOIN wechat_client w ON w.client_id = c.id
            WHERE n.biz_id = ? AND t.id = ? AND a.id = ?
            """;

    private final JdbcClient jdbc;

    AppClientRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<AppClient> findAll(TenantScope scope, long appId) {
        return jdbc.sql(CLIENTS + " ORDER BY c.id")
                .params(scope.bizId(), scope.tenantId(), appId)
                .query(AppClient.class)
                .list();
    }

    Optional<AppClient> findById(TenantScope scope, long appId, long id) {
        return jdbc.sql(CLIENTS + " AND c.id = ?")
                .params(scope.bizId(), scope.tenantId(), appId, id)
                .query(AppClient.class)
                .optional();
    }

    OptionalLong insert(TenantScope scope, long appId, String name, ClientType type) {
        var keys = new GeneratedKeyHolder();
        int count = jdbc.sql("""
                INSERT INTO app_client (app_id, name, client_type)
                SELECT a.id, ?, ? FROM tenant_app a
                JOIN tenant_info t ON t.id = a.tenant_id
                JOIN iam_namespace n ON n.id = t.namespace_id
                WHERE n.biz_id = ? AND t.id = ? AND a.id = ?
                """)
                .params(name, type.name(), scope.bizId(), scope.tenantId(), appId)
                .update(keys, "id");
        if (count == 0) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(keys.getKey().longValue());
    }

    boolean update(
            TenantScope scope,
            long appId,
            long id,
            String name,
            ClientType type,
            boolean enabled,
            long version) {
        return jdbc.sql(
                """
                        UPDATE app_client
                        SET version = version + 1,
                            session_version = session_version + CASE WHEN enabled AND NOT ? THEN 1 ELSE 0 END,
                            name = ?, client_type = ?, enabled = ?
                        WHERE id = ? AND version = ? AND app_id = ? AND app_id IN (
                            SELECT a.id FROM tenant_app a JOIN tenant_info t ON t.id = a.tenant_id
                            JOIN iam_namespace n ON n.id = t.namespace_id
                            WHERE n.biz_id = ? AND t.id = ?
                        )
                        """)
                .params(enabled,
                        name,
                        type.name(),
                        enabled,
                        id,
                        version,
                        appId,
                        scope.bizId(),
                        scope.tenantId())
                .update() == 1;
    }
}
