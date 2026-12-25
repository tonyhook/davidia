package com.addavidia.platform.core.app;

import java.util.Optional;

import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.wechat.WechatService.Credentials;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class WechatClientRepository {
    private static final String ACTIVE_CLIENT = """
            FROM wechat_client w
            JOIN app_client c ON c.id = w.client_id AND c.enabled
                AND c.client_type = 'WECHAT_MINI_PROGRAM'
            JOIN tenant_app a ON a.id = c.app_id AND a.enabled
            JOIN tenant_info t ON t.id = a.tenant_id AND t.enabled
            JOIN iam_namespace n ON n.id = t.namespace_id
            JOIN biz_domain b ON b.id = n.biz_id AND b.enabled
            """;

    private final JdbcClient jdbc;

    WechatClientRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<AppRoute> route(String wechatAppId, String slug) {
        return jdbc.sql("""
                SELECT b.id AS biz_id, t.id AS tenant_id, a.id AS app_id, c.id AS client_id,
                       a.session_version AS app_version, c.session_version AS client_version
                """ + ACTIVE_CLIENT + """
                JOIN biz_plugin p ON p.biz_id = b.id AND p.enabled
                WHERE w.wechat_app_id = ? AND p.plugin_slug = ?
                """)
                .params(wechatAppId, slug)
                .query((row, index) -> new AppRoute(
                        new AppScope(
                                row.getLong("biz_id"),
                                row.getLong("tenant_id"),
                                row.getLong("app_id")),
                        row.getLong("client_id"),
                        row.getLong("app_version"),
                        row.getLong("client_version")))
                .optional();
    }

    Optional<Credentials> credentials(long clientId) {
        return jdbc
                .sql("SELECT w.wechat_app_id, w.app_secret " + ACTIVE_CLIENT + "WHERE c.id = ?")
                .param(clientId)
                .query((row, index) -> new Credentials(row.getString(1), row.getBytes(2)))
                .optional();
    }

    void insert(long newClientId, String appId, byte[] secret) {
        jdbc.sql("""
                INSERT INTO wechat_client (client_id, wechat_app_id, app_secret)
                VALUES (?, ?, ?)
                """).params(newClientId, appId, secret).update();
    }

    void replace(TenantScope scope, long appId, long id, byte[] secret) {
        jdbc.sql("""
                UPDATE wechat_client SET app_secret = ?
                WHERE client_id = ? AND client_id IN (
                    SELECT c.id FROM app_client c JOIN tenant_app a ON a.id = c.app_id
                    JOIN tenant_info t ON t.id = a.tenant_id
                    JOIN iam_namespace n ON n.id = t.namespace_id
                    WHERE n.biz_id = ? AND t.id = ? AND a.id = ?
                )
                """).params(secret, id, scope.bizId(), scope.tenantId(), appId).update();
    }
}
