package cc.tonyhook.davidia.core.tenant;

import java.io.Serializable;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Repository;

@Repository
class Workspaces {
    record Workspace(long id, String name, boolean administrator) {
    }

    record Scope(long tenantId, long tenantVersion, long memberId,
            long memberVersion) implements Serializable {
    }

    record Membership(Workspace workspace, Scope scope) {
    }

    private final JdbcClient jdbc;

    Workspaces(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Membership> list(long userId) {
        return jdbc.sql("""
                SELECT t.id, t.name, g.member_id IS NOT NULL AS administrator,
                       t.session_version AS tenant_version,
                       m.id AS member_id, m.session_version AS member_version
                FROM tenant_member m
                JOIN tenant_info t ON t.id = m.tenant_id
                JOIN iam_user u ON u.id = m.user_id
                LEFT JOIN tenant_platform_role_grant g
                  ON g.member_id = m.id AND g.role_code = 'TENANT_ADMIN'
                WHERE u.id = ? AND u.enabled AND t.enabled AND m.enabled
                  AND (u.owner_tenant_id IS NULL OR u.owner_tenant_id = t.id)
                ORDER BY t.name, t.id
                """)
                .param(userId)
                .query((rs, row) -> {
                    long id = rs.getLong("id");
                    var workspace = new Workspace(
                            id,
                            rs.getString("name"),
                            rs.getBoolean("administrator"));
                    var scope = new Scope(
                            id,
                            rs.getLong("tenant_version"),
                            rs.getLong("member_id"),
                            rs.getLong("member_version"));

                    return new Membership(workspace, scope);
                })
                .list();
    }

    void requireBusinessAccount(long userId) {
        boolean businessAccount = jdbc.sql("""
                SELECT u.id FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                WHERE u.id = ? AND u.enabled AND u.owner_tenant_id IS NULL
                  AND n.biz_id IS NOT NULL
                """)
                .param(userId)
                .query(Long.class)
                .optional()
                .isPresent();

        if (!businessAccount) {
            throw new AccessDeniedException("Business account required");
        }
    }

    Scope requireScope(long userId, long tenantId) {
        return list(userId).stream()
                .map(Membership::scope)
                .filter(scope -> scope.tenantId() == tenantId)
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("Tenant membership required"));
    }
}
