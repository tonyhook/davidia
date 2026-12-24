package com.addavidia.platform.core.auth;

import java.util.List;
import java.util.Optional;

import com.addavidia.platform.core.auth.TenantManagement.Tenant;
import com.addavidia.platform.core.auth.TenantManagement.TenantEntry;
import com.addavidia.platform.core.error.InvalidInputException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class TenantRepository {
    private final JdbcClient jdbc;

    TenantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<AccessibleTenant> findForMember(long bizId, long userId) {
        return jdbc.sql("""
                SELECT t.id, t.name
                FROM tenant_member m
                JOIN tenant_info t ON t.id = m.tenant_id
                JOIN iam_namespace n ON n.id = t.namespace_id
                WHERE n.biz_id = ? AND m.user_id = ? AND t.enabled AND m.enabled
                ORDER BY t.id
                """)
                .param(bizId)
                .param(userId)
                .query(AccessibleTenant.class)
                .list();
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

    List<Tenant> findAll(long bizId) {
        return jdbc.sql("""
                SELECT t.id, t.name, t.enabled, t.namespace_id, e.host, t.version
                FROM tenant_info t
                JOIN iam_namespace n ON n.id = t.namespace_id
                JOIN platform_entry e ON e.namespace_id = n.id
                WHERE n.biz_id = ?
                ORDER BY t.id
                """)
                .param(bizId)
                .query(Tenant.class)
                .list();
    }

    Optional<Tenant> findById(long bizId, long id) {
        return jdbc.sql("""
                SELECT t.id, t.name, t.enabled, t.namespace_id, e.host, t.version
                FROM tenant_info t
                JOIN iam_namespace n ON n.id = t.namespace_id
                JOIN platform_entry e ON e.namespace_id = n.id
                WHERE n.biz_id = ? AND t.id = ?
                """)
                .param(bizId)
                .param(id)
                .query(Tenant.class)
                .optional();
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
        return jdbc
                .sql("""
                        UPDATE tenant_info
                        SET name = ?, enabled = ?, version = version + 1
                        WHERE namespace_id IN (SELECT id FROM iam_namespace WHERE biz_id = ?) AND id = ? AND version = ?
                        """)
                .param(name)
                .param(enabled)
                .param(bizId)
                .param(id)
                .param(version)
                .update() == 1;
    }

    void appoint(long namespaceId, long tenantId, long userId) {
        if (jdbc.sql("""
                SELECT id
                FROM iam_user
                WHERE id = ? AND namespace_id = ? AND owner_tenant_id IS NULL
                  AND enabled AND username IS NOT NULL FOR UPDATE
                """)
                .param(userId)
                .param(namespaceId)
                .query(Long.class)
                .optional()
                .isEmpty()) {
            throw new InvalidInputException();
        }
        var member = jdbc.sql("""
                SELECT id
                FROM tenant_member
                WHERE tenant_id = ? AND user_id = ?
                """)
                .param(tenantId)
                .param(userId)
                .query(Long.class)
                .optional();
        long id = member.orElseGet(() -> insertMember(namespaceId, tenantId, userId));
        if (member.isPresent()) {
            jdbc.sql("UPDATE tenant_member SET enabled = TRUE WHERE id = ?")
                    .param(id)
                    .update();
            if (jdbc.sql("""
                    SELECT member_id
                    FROM tenant_platform_role_grant
                    WHERE member_id = ? AND role_code = 'TENANT_ADMIN'
                    """)
                    .param(id)
                    .query(Long.class)
                    .optional()
                    .isPresent()) {
                return;
            }
        }
        grantRole(id, TenantPlatformRole.TENANT_ADMIN);
    }
}
