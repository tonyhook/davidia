package com.addavidia.platform.core.auth;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class AccountDirectoryRepository {
    private final JdbcClient jdbc;

    AccountDirectoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Long> findNamespace(long userId) {
        return jdbc.sql("""
                SELECT namespace_id
                FROM iam_user
                WHERE id = ?
                """)
                .param(userId)
                .query(Long.class)
                .optional();
    }

    List<ManagedAccount> findAccounts(long namespaceId, PlatformRole role) {
        return jdbc.sql("""
                SELECT u.id, u.username, u.enabled, NULL AS member_id,
                    TRUE AS member_enabled,
                    g.user_id IS NOT NULL AS administrator, FALSE AS external
                FROM iam_user u
                LEFT JOIN platform_role_grant g ON g.user_id = u.id
                  AND g.role_code = ?
                WHERE u.namespace_id = ? AND u.owner_tenant_id IS NULL
                  AND u.username IS NOT NULL
                ORDER BY u.id
                """)
                .param(role.name())
                .param(namespaceId)
                .query(ManagedAccount.class)
                .list();
    }

    List<ManagedAccount> findMembers(long namespaceId, long tenantId) {
        return jdbc.sql("""
                SELECT u.id, u.username, u.enabled, m.id AS member_id,
                    m.enabled AS member_enabled,
                    g.member_id IS NOT NULL AS administrator,
                    u.owner_tenant_id IS NULL AS external
                FROM tenant_member m
                JOIN iam_user u ON u.id = m.user_id
                LEFT JOIN tenant_platform_role_grant g ON g.member_id = m.id
                  AND g.role_code = 'TENANT_ADMIN'
                WHERE m.tenant_id = ? AND m.namespace_id = ?
                  AND (u.owner_tenant_id = m.tenant_id OR u.owner_tenant_id IS NULL)
                ORDER BY m.id
                """)
                .param(tenantId)
                .param(namespaceId)
                .query(ManagedAccount.class)
                .list();
    }

    long sessionVersion(long id) {
        return jdbc.sql("SELECT session_version FROM iam_user WHERE id = ?")
                .param(id)
                .query(Long.class)
                .single();
    }

    void enable(long id, boolean enabled) {
        jdbc.sql("""
                UPDATE iam_user
                SET enabled = ?, session_version = session_version + 1
                WHERE id = ? AND enabled <> ?
                """)
                .param(enabled)
                .param(id)
                .param(enabled)
                .update();
    }

    void enableMember(long memberId, boolean enabled) {
        jdbc.sql("UPDATE tenant_member SET enabled = ? WHERE id = ?")
                .param(enabled)
                .param(memberId)
                .update();
    }

    void revokePlatform(long id, PlatformRole role) {
        jdbc.sql("""
                DELETE FROM platform_role_grant
                WHERE user_id = ? AND role_code = ?
                """)
                .param(id)
                .param(role.name())
                .update();
    }

    void revokeTenant(long memberId) {
        jdbc.sql("""
                DELETE FROM tenant_platform_role_grant
                WHERE member_id = ? AND role_code = 'TENANT_ADMIN'
                """)
                .param(memberId)
                .update();
    }
}
