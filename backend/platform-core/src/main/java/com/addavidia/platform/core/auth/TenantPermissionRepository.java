package com.addavidia.platform.core.auth;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class TenantPermissionRepository {
    private final JdbcClient jdbc;

    TenantPermissionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    boolean hasPermission(
            AccountPrincipal principal,
            long tenantId,
            String slug,
            String permission) {
        return jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1
                    FROM tenant_member m
                    JOIN tenant_info t ON t.id = m.tenant_id
                    JOIN iam_namespace n ON n.id = t.namespace_id
                    JOIN biz_domain b ON b.id = n.biz_id
                    JOIN biz_plugin p ON p.biz_id = b.id
                    JOIN tenant_role_grant rg ON rg.member_id = m.id AND rg.tenant_id = t.id
                    JOIN tenant_role_permission rp ON rp.role_id = rg.role_id
                    JOIN tenant_package_grant g ON g.tenant_id = t.id AND g.biz_id = b.id
                    JOIN biz_package_permission bp ON bp.package_id = g.package_id
                        AND bp.permission_key = rp.permission_key
                    WHERE b.id = ? AND b.enabled
                      AND t.id = ? AND t.enabled AND m.user_id = ? AND m.enabled
                      AND p.plugin_slug = ? AND p.enabled AND rp.permission_key = ?
                )
                """)
                .param(principal.bizId())
                .param(tenantId)
                .param(principal.userId())
                .param(slug)
                .param(permission)
                .query(Boolean.class)
                .single();
    }
}
