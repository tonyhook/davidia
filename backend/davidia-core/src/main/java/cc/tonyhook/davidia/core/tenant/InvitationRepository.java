package cc.tonyhook.davidia.core.tenant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.tenant.Invitations.CreateInvitation;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Repository;

@Repository
class InvitationRepository {
    record Role(long id, String name) {
    }

    record Invitation(long id, long tenantId, String tenant, long issuerId, String issuer,
            Long recipientId, String recipient, boolean administrator, boolean approval,
            long expiresAt, String state) {
    }

    private static final String DETAILS = """
            SELECT i.id, i.tenant_id, t.name AS tenant, i.issuer_id, u.username AS issuer,
                   i.recipient_id, r.username AS recipient, i.administrator, i.approval,
                   i.expires_at, i.state
            FROM tenant_invitation i
            JOIN tenant_info t ON t.id = i.tenant_id AND t.enabled
            JOIN tenant_member m ON m.id = i.issuer_id AND m.tenant_id = t.id
            JOIN iam_user u ON u.id = m.user_id
            LEFT JOIN iam_user r ON r.id = i.recipient_id
            """;

    private final JdbcClient jdbc;

    InvitationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    boolean administrator(long tenantId, long memberId) {
        return jdbc.sql("""
                SELECT g.member_id FROM tenant_platform_role_grant g
                JOIN tenant_member m ON m.id = g.member_id
                JOIN iam_user u ON u.id = m.user_id
                WHERE m.tenant_id = ? AND m.id = ? AND m.enabled AND u.enabled
                  AND g.role_code = 'TENANT_ADMIN'
                """).param(tenantId).param(memberId).query(Long.class).optional().isPresent();
    }

    List<Role> choices(long tenantId, long memberId, boolean admin) {
        String sql = "SELECT id, name FROM iam_role WHERE tenant_id = ?";
        if (admin) {
            return jdbc.sql(sql + " ORDER BY name").param(tenantId).query(Role.class).list();
        }

        return jdbc.sql(sql + """
                 AND id IN (
                    SELECT role_id FROM iam_role_member WHERE member_id = ?
                    UNION
                    SELECT l.role_id FROM iam_role_group l
                    JOIN iam_user_group g ON g.id = l.group_id
                    JOIN iam_group_member m ON m.group_id = g.id
                    WHERE g.tenant_id = ? AND m.member_id = ?
                ) ORDER BY name
                """)
                .param(tenantId)
                .param(memberId)
                .param(tenantId)
                .param(memberId)
                .query(Role.class)
                .list();
    }

    Map<Long, List<Role>> roles(List<Long> ids) {
        var roles = new HashMap<Long, List<Role>>();
        if (ids.isEmpty()) {
            return roles;
        }

        jdbc.sql("""
                SELECT l.invitation_id, l.role_id, r.name FROM tenant_invitation_role l
                JOIN tenant_invitation i ON i.id = l.invitation_id
                LEFT JOIN iam_role r ON r.id = l.role_id AND r.tenant_id = i.tenant_id
                WHERE i.id IN (:ids) ORDER BY r.name
                """).param("ids", ids).query(rs -> {
            var role = new Role(rs.getLong("role_id"), rs.getString("name"));
            roles.computeIfAbsent(rs.getLong("invitation_id"), key -> new ArrayList<>())
                    .add(role);
        });

        return roles;
    }

    List<Role> roles(long id) {
        return roles(List.of(id)).getOrDefault(id, List.of());
    }

    boolean active(long tenantId, long memberId) {
        return jdbc.sql("""
                SELECT m.id FROM tenant_member m JOIN iam_user u ON u.id = m.user_id
                WHERE m.tenant_id = ? AND m.id = ? AND u.enabled AND m.enabled
                """).param(tenantId).param(memberId).query(Long.class).optional().isPresent();
    }

    long recipientNamespace(long tenantId, long userId, boolean lock) {
        String sql = """
                SELECT u.namespace_id FROM iam_user u
                JOIN tenant_info t ON t.namespace_id = u.namespace_id
                WHERE t.id = ? AND u.id = ? AND u.enabled AND u.owner_tenant_id IS NULL
                  AND NOT EXISTS (SELECT 1 FROM tenant_member m WHERE m.tenant_id = t.id AND m.user_id = u.id)
                """;

        return jdbc.sql(lock ? sql + " FOR UPDATE" : sql)
                .param(tenantId)
                .param(userId)
                .query(Long.class)
                .optional()
                .orElseThrow(
                        () -> new AccessDeniedException("Ineligible invitation recipient"));
    }

    void insert(
            Workspaces.Scope scope,
            CreateInvitation input,
            String digest,
            long expiresAt) {
        var key = new GeneratedKeyHolder();
        jdbc.sql(
                """
                        INSERT INTO tenant_invitation
                            (tenant_id, issuer_id, token_digest, expires_at, administrator, approval, state)
                        VALUES (?, ?, ?, ?, ?, ?, 'OPEN')
                        """)
                .param(scope.tenantId())
                .param(scope.memberId())
                .param(digest)
                .param(expiresAt)
                .param(input.administrator())
                .param(input.approval())
                .update(key, "id");

        for (long role : input.roleIds()) {
            jdbc.sql(
                    "INSERT INTO tenant_invitation_role (invitation_id, role_id) VALUES (?, ?)")
                    .param(key.getKey().longValue())
                    .param(role)
                    .update();
        }
    }

    List<Invitation> list(long tenantId, long memberId, boolean admin) {
        return jdbc.sql(DETAILS
                + """
                        WHERE i.tenant_id = ?
                          AND (i.issuer_id = ? OR (? AND i.state IN ('PENDING', 'TRANSFERRED')))
                        ORDER BY i.id DESC
                        """)
                .param(tenantId)
                .param(memberId)
                .param(admin)
                .query(Invitation.class)
                .list();
    }

    Invitation find(String digest, boolean lock) {
        String sql = DETAILS + " WHERE i.token_digest = ?";
        return jdbc.sql(lock ? sql + " FOR UPDATE" : sql)
                .param(digest)
                .query(Invitation.class)
                .optional()
                .orElseThrow(ResourceConflictException::new);
    }

    Invitation pending(long tenantId, long id) {
        return jdbc.sql(DETAILS
                + " WHERE i.tenant_id = ? AND i.id = ? AND i.state IN ('PENDING', 'TRANSFERRED') FOR UPDATE")
                .param(tenantId)
                .param(id)
                .query(Invitation.class)
                .optional()
                .orElseThrow(ResourceConflictException::new);
    }

    void resolve(Invitation invitation, long recipient, String state) {
        int changed = jdbc.sql("""
                UPDATE tenant_invitation SET recipient_id = ?, state = ?
                WHERE id = ? AND state = ? AND expires_at > ?
                """)
                .param(recipient)
                .param(state)
                .param(invitation.id())
                .param(invitation.state())
                .param(System.currentTimeMillis())
                .update();

        if (changed != 1) {
            throw new ResourceConflictException();
        }
    }

    void grant(long tenantId, long memberId, List<Role> roles) {
        for (Role role : roles) {
            int changed = jdbc.sql(
                    "UPDATE iam_role SET version = version + 1 WHERE tenant_id = ? AND id = ?")
                    .param(tenantId)
                    .param(role.id())
                    .update();
            if (changed != 1) {
                throw new ResourceConflictException();
            }

            jdbc.sql("INSERT INTO iam_role_member (role_id, member_id) VALUES (?, ?)")
                    .param(role.id())
                    .param(memberId)
                    .update();
        }
    }
}
