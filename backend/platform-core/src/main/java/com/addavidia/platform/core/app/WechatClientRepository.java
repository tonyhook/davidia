package com.addavidia.platform.core.app;

import com.addavidia.platform.core.auth.TenantScope;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class WechatClientRepository {
    private final JdbcClient jdbc;

    WechatClientRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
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
