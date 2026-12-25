package com.addavidia.platform.core.app;

import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.plugin.BusinessPlugin;
import com.addavidia.platform.core.plugin.PluginRegistry;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AppSessionAdmin {
    private final PluginRegistry plugins;
    private final JdbcClient jdbc;
    private final StringRedisTemplate redis;

    public AppSessionAdmin(PluginRegistry plugins, JdbcClient jdbc, StringRedisTemplate redis) {
        this.plugins = plugins;
        this.jdbc = jdbc;
        this.redis = redis;
    }

    public void revokeBySubject(
            TenantScope scope,
            long appId,
            Class<? extends BusinessPlugin> plugin,
            String subject) {
        String slug = plugins.pluginSlug(plugin);
        long version = jdbc.sql("""
                SELECT a.session_version FROM tenant_app a
                JOIN tenant_info t ON t.id = a.tenant_id
                JOIN iam_namespace n ON n.id = t.namespace_id
                WHERE n.biz_id = ? AND t.id = ? AND a.id = ?
                """)
                .params(scope.bizId(), scope.tenantId(), appId)
                .query(Long.class)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);

        AppSessions.revokeSubject(redis, slug, appId, version, subject);
    }
}
