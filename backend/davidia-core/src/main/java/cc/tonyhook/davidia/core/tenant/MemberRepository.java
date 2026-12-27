package cc.tonyhook.davidia.core.tenant;

import java.util.List;

import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Repository;

@Repository
class MemberRepository {
    record Administrator(long namespaceId, long memberId) {
    }
    record Member(long id, String username, boolean tenantOwned, boolean administrator,
            boolean enabled, boolean membershipEnabled, boolean accountEnabled) {
    }

    private final JdbcClient jdbc;

    MemberRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Administrator requireAdministrator(Workspaces.Scope scope, long userId, boolean lock) {
        String sql = """
                SELECT t.namespace_id, m.id AS member_id
                FROM tenant_info t
                JOIN tenant_member m ON m.tenant_id = t.id
                JOIN iam_user u ON u.id = m.user_id
                JOIN tenant_platform_role_grant g ON g.member_id = m.id
                WHERE t.id = ? AND u.id = ? AND g.role_code = 'TENANT_ADMIN'
                  AND t.session_version = ? AND m.id = ? AND m.session_version = ?
                  AND t.enabled AND m.enabled AND u.enabled
                  AND (u.owner_tenant_id IS NULL OR u.owner_tenant_id = t.id)
                """;

        return jdbc.sql(lock ? sql + " FOR UPDATE" : sql)
                .param(scope.tenantId())
                .param(userId)
                .param(scope.tenantVersion())
                .param(scope.memberId())
                .param(scope.memberVersion())
                .query(Administrator.class)
                .optional()
                .orElseThrow(() -> new AccessDeniedException("Tenant administrator required"));
    }

    List<Member> members(long tenantId) {
        return jdbc.sql("""
                SELECT m.id, u.username, u.owner_tenant_id IS NOT NULL AS tenant_owned,
                       g.member_id IS NOT NULL AS administrator,
                       m.enabled AND u.enabled AS enabled,
                       m.enabled AS membership_enabled, u.enabled AS account_enabled
                FROM tenant_member m
                JOIN iam_user u ON u.id = m.user_id
                LEFT JOIN tenant_platform_role_grant g
                  ON g.member_id = m.id AND g.role_code = 'TENANT_ADMIN'
                WHERE m.tenant_id = ?
                ORDER BY u.username
                """)
                .param(tenantId)
                .query(Member.class)
                .list();
    }

    boolean lockMember(long tenantId, long memberId) {
        return jdbc.sql("""
                SELECT m.enabled AND u.enabled
                FROM tenant_member m JOIN iam_user u ON u.id = m.user_id
                WHERE m.tenant_id = ? AND m.id = ? FOR UPDATE
                """)
                .param(tenantId)
                .param(memberId)
                .query(Boolean.class)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    void revokeAdministrator(long memberId) {
        jdbc.sql(
                "DELETE FROM tenant_platform_role_grant WHERE member_id = ? AND role_code = 'TENANT_ADMIN'")
                .param(memberId)
                .update();
    }

    void changeStatus(long memberId, boolean enabled) {
        jdbc.sql("""
                UPDATE tenant_member SET enabled = ?,
                    session_version = session_version + CASE WHEN ? THEN 0 ELSE 1 END
                WHERE id = ? AND enabled <> ?
                """).param(enabled).param(enabled).param(memberId).param(enabled).update();
    }
}
