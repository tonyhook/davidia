package com.addavidia.platform.core.auth;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class TenantPermissionRepository {
    private static final String EFFECTIVE_PERMISSIONS = """
            FROM tenant_member m
            JOIN tenant_info t ON t.id = m.tenant_id
            JOIN iam_namespace n ON n.id = t.namespace_id
            JOIN biz_domain b ON b.id = n.biz_id
            JOIN biz_plugin p ON p.biz_id = b.id AND p.enabled
            JOIN tenant_role_grant rg ON rg.member_id = m.id AND rg.tenant_id = t.id
            JOIN tenant_role_permission rp ON rp.role_id = rg.role_id
            JOIN tenant_package_grant g ON g.tenant_id = t.id AND g.biz_id = b.id
            JOIN biz_package_permission bp ON bp.package_id = g.package_id
                AND bp.permission_key = rp.permission_key
            WHERE b.id = ? AND b.enabled
              AND t.id = ? AND t.enabled AND m.user_id = ? AND m.enabled
            """;

    private final JdbcClient jdbc;

    TenantPermissionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<String> platformRoles(AccountPrincipal principal, long tenantId) {
        return jdbc.sql("""
                SELECT r.role_code FROM tenant_member m
                JOIN tenant_info t ON t.id = m.tenant_id
                JOIN iam_namespace n ON n.id = t.namespace_id
                JOIN biz_domain b ON b.id = n.biz_id
                JOIN tenant_platform_role_grant r ON r.member_id = m.id
                WHERE b.id = ? AND b.enabled
                  AND t.id = ? AND t.enabled AND m.user_id = ? AND m.enabled
                ORDER BY r.role_code
                """)
                .param(principal.bizId())
                .param(tenantId)
                .param(principal.userId())
                .query(String.class)
                .list();
    }

    boolean hasMembership(AccountPrincipal principal, long tenantId, String slug) {
        return jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM tenant_member m
                    JOIN tenant_info t ON t.id = m.tenant_id
                    JOIN iam_namespace n ON n.id = t.namespace_id
                    JOIN biz_domain b ON b.id = n.biz_id
                    JOIN biz_plugin p ON p.biz_id = b.id
                    WHERE b.id = ? AND b.enabled
                      AND t.id = ? AND t.enabled AND m.user_id = ? AND m.enabled
                      AND p.plugin_slug = ? AND p.enabled
                )
                """)
                .param(principal.bizId())
                .param(tenantId)
                .param(principal.userId())
                .param(slug)
                .query(Boolean.class)
                .single();
    }

    boolean hasPermission(
            AccountPrincipal principal,
            long tenantId,
            String slug,
            String permission) {
        return jdbc
                .sql("SELECT EXISTS (SELECT 1 " + EFFECTIVE_PERMISSIONS
                        + " AND p.plugin_slug = ? AND rp.permission_key = ?)")
                .param(principal.bizId())
                .param(tenantId)
                .param(principal.userId())
                .param(slug)
                .param(permission)
                .query(Boolean.class)
                .single();
    }

    List<String> findPermissions(AccountPrincipal principal, long tenantId) {
        return jdbc
                .sql("SELECT DISTINCT rp.permission_key, p.display_order, p.plugin_slug "
                        + EFFECTIVE_PERMISSIONS + """
                                AND rp.permission_key LIKE CONCAT(p.plugin_slug, ':%')
                                ORDER BY p.display_order, p.plugin_slug, rp.permission_key
                                """)
                .param(principal.bizId())
                .param(tenantId)
                .param(principal.userId())
                .query((rs, row) -> rs.getString("permission_key"))
                .list();
    }
}
