package cc.tonyhook.davidia.core.tenant;

import java.util.List;
import java.util.Optional;

import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.tenant.TenantManagement.Tenant;
import cc.tonyhook.davidia.core.tenant.TenantManagement.TenantEntry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class TenantRepository {
    private static final String TENANTS = """
            SELECT t.id, t.name, t.enabled, t.namespace_id, e.host, t.version,
                   (SELECT COUNT(*) FROM tenant_member m
                    JOIN iam_user u ON u.id = m.user_id
                    JOIN tenant_platform_role_grant g ON g.member_id = m.id
                    WHERE m.tenant_id = t.id AND u.enabled AND m.enabled
                      AND g.role_code = 'TENANT_ADMIN') AS active_administrators
            FROM tenant_info t
            JOIN iam_namespace n ON n.id = t.namespace_id
            JOIN platform_entry e ON e.namespace_id = n.id
            WHERE n.biz_id = ?
            """;

    private final JdbcClient jdbc;

    TenantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<TenantEntry> findEntries(long bizId) {
        return jdbc.sql("""
                SELECT n.id AS namespace_id, e.host, n.is_primary AS primary_entry
                FROM iam_namespace n
                JOIN platform_entry e ON e.namespace_id = n.id
                WHERE n.biz_id = ?
                ORDER BY n.is_primary DESC, e.host
                """)
                .param(bizId)
                .query(TenantEntry.class)
                .list();
    }

    List<TenantManagement.Candidate> candidates(long bizId, long namespaceId) {
        return jdbc.sql("""
                SELECT u.id, u.username FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                WHERE n.biz_id = ? AND n.id = ?
                  AND u.enabled AND u.owner_tenant_id IS NULL
                ORDER BY u.username
                """)
                .param(bizId)
                .param(namespaceId)
                .query(TenantManagement.Candidate.class)
                .list();
    }

    boolean lockCandidate(long namespaceId, long userId) {
        return jdbc.sql("""
                SELECT id FROM iam_user
                WHERE namespace_id = ? AND id = ? AND enabled AND owner_tenant_id IS NULL
                FOR UPDATE
                """)
                .param(namespaceId)
                .param(userId)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    List<Tenant> findAll(long bizId) {
        return jdbc.sql(TENANTS + " ORDER BY t.id").param(bizId).query(Tenant.class).list();
    }

    Optional<Tenant> findById(long bizId, long id) {
        return jdbc.sql(TENANTS + " AND t.id = ?")
                .param(bizId)
                .param(id)
                .query(Tenant.class)
                .optional();
    }

    long lockEnabled(long tenantId) {
        return jdbc.sql("""
                SELECT namespace_id FROM tenant_info
                WHERE id = ? AND enabled FOR UPDATE
                """)
                .param(tenantId)
                .query(Long.class)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    List<Long> lockAdministrators(long tenantId) {
        return jdbc.sql("""
                SELECT m.id FROM tenant_member m
                JOIN iam_user u ON u.id = m.user_id
                JOIN tenant_platform_role_grant g ON g.member_id = m.id
                WHERE m.tenant_id = ? AND u.enabled AND m.enabled
                  AND g.role_code = 'TENANT_ADMIN'
                ORDER BY m.id FOR UPDATE
                """)
                .param(tenantId)
                .query(Long.class)
                .list();
    }

    long ensureMember(long namespaceId, long tenantId, long userId) {
        return jdbc.sql(
                "SELECT id, enabled FROM tenant_member WHERE tenant_id = ? AND user_id = ? FOR UPDATE")
                .param(tenantId)
                .param(userId)
                .query((rs, row) -> {
                    if (!rs.getBoolean("enabled")) {
                        throw new ResourceConflictException();
                    }
                    return rs.getLong("id");
                })
                .optional()
                .orElseGet(() -> insertMember(namespaceId, tenantId, userId));
    }

    long insert(long namespaceId, String name) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO tenant_info(namespace_id, name) VALUES (?, ?)")
                .param(namespaceId)
                .param(name)
                .update(keys, "id");

        return keys.getKey().longValue();
    }

    long insertMember(long namespaceId, long tenantId, long userId) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO tenant_member (namespace_id, tenant_id, user_id) VALUES (?, ?, ?)
                """)
                .param(namespaceId)
                .param(tenantId)
                .param(userId)
                .update(keys, "id");

        return keys.getKey().longValue();
    }

    void grantRole(long memberId, TenantPlatformRole role) {
        jdbc.sql("""
                INSERT INTO tenant_platform_role_grant (member_id, role_code)
                VALUES (?, ?)
                """)
                .param(memberId)
                .param(role.name())
                .update();
    }

    boolean update(long bizId, long id, String name, boolean enabled, long version) {
        return jdbc.sql("""
                UPDATE tenant_info
                SET name = ?,
                    session_version = session_version
                        + CASE WHEN enabled AND NOT ? THEN 1 ELSE 0 END,
                    enabled = ?, version = version + 1
                WHERE namespace_id IN (SELECT id FROM iam_namespace WHERE biz_id = ?)
                  AND id = ? AND version = ?
                """)
                .param(name)
                .param(enabled)
                .param(enabled)
                .param(bizId)
                .param(id)
                .param(version)
                .update() == 1;
    }
}
