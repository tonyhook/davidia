package com.addavidia.platform.core.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {
    private final JdbcClient jdbc;

    UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Credentials> findCredentials(long namespaceId, String username) {
        return jdbc.sql("""
                SELECT u.id, u.username, u.password_hash, n.biz_id,
                       u.session_version, g.role_code
                FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                LEFT JOIN biz_domain b ON b.id = n.biz_id
                LEFT JOIN platform_role_grant g ON g.user_id = u.id
                    AND (g.role_code <> ? OR (n.is_primary AND u.owner_tenant_id IS NULL))
                WHERE n.id = ?
                  AND u.enabled AND u.username = ?
                  AND u.password_hash IS NOT NULL
                  AND (n.biz_id IS NULL OR b.enabled)
                """)
                .param(PlatformRole.BIZ_ADMIN.name())
                .param(namespaceId)
                .param(username)
                .query(UserRepository::credentials);
    }

    Optional<Set<PlatformRole>> findCoreRoles(long userId, long sessionVersion) {
        return jdbc.sql("""
                SELECT g.role_code
                FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                JOIN platform_entry e ON e.namespace_id = n.id
                LEFT JOIN platform_role_grant g ON g.user_id = u.id
                  AND g.role_code = 'GLOBAL_ADMIN'
                WHERE u.id = ? AND u.enabled AND u.session_version = ?
                  AND n.biz_id IS NULL AND e.host IS NULL
                """)
                .param(userId)
                .param(sessionVersion)
                .query(UserRepository::entryRoles);
    }

    Optional<Set<PlatformRole>> findBusinessRoles(
            long userId,
            long bizId,
            long sessionVersion,
            String host) {
        return jdbc.sql("""
                SELECT g.role_code
                FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                JOIN platform_entry e ON e.namespace_id = n.id
                JOIN biz_domain b ON b.id = n.biz_id
                LEFT JOIN platform_role_grant g ON g.user_id = u.id
                    AND (g.role_code <> ? OR (n.is_primary AND u.owner_tenant_id IS NULL))
                WHERE u.id = ? AND b.id = ? AND b.enabled
                  AND e.host = ? AND u.enabled AND u.session_version = ?
                """)
                .param(PlatformRole.BIZ_ADMIN.name())
                .param(userId)
                .param(bizId)
                .param(host)
                .param(sessionVersion)
                .query(UserRepository::entryRoles);
    }

    Optional<CurrentUserProfile> findProfile(
            long userId,
            long namespaceId,
            long sessionVersion) {
        return jdbc.sql("""
                SELECT u.id, u.username, n.biz_id, g.role_code,
                       COALESCE(b.name, 'Davidia') AS entry_name
                FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                LEFT JOIN biz_domain b ON b.id = n.biz_id
                LEFT JOIN platform_role_grant g ON g.user_id = u.id
                    AND (g.role_code <> ? OR (n.is_primary AND u.owner_tenant_id IS NULL))
                WHERE u.id = ?
                  AND u.enabled AND u.session_version = ? AND u.namespace_id = ?
                  AND (n.biz_id IS NULL OR b.enabled)
                """)
                .param(PlatformRole.BIZ_ADMIN.name())
                .param(userId)
                .param(sessionVersion)
                .param(namespaceId)
                .query(UserRepository::profile);
    }

    Optional<Long> lockUninitializedAdmin() {
        return jdbc.sql("""
                SELECT u.id
                FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                JOIN platform_role_grant g ON g.user_id = u.id
                WHERE u.username = 'admin'
                  AND n.biz_id IS NULL
                  AND u.password_hash IS NULL
                  AND g.role_code = ?
                FOR UPDATE
                """)
                .param(PlatformRole.GLOBAL_ADMIN.name())
                .query(Long.class)
                .optional();
    }

    void updatePasswordHash(long id, String passwordHash) {
        jdbc.sql("UPDATE iam_user SET password_hash = ? WHERE id = ?")
                .param(passwordHash)
                .param(id)
                .update();
    }

    Optional<String> currentHash(AccountPrincipal principal) {
        return jdbc.sql("""
                SELECT password_hash
                FROM iam_user
                WHERE id = ? AND enabled AND session_version = ?
                """)
                .param(principal.userId())
                .param(principal.sessionVersion())
                .query(String.class)
                .optional();
    }

    boolean replacePassword(long userId, long sessionVersion, String hash) {
        return jdbc.sql("""
                UPDATE iam_user
                SET password_hash = ?, session_version = session_version + 1
                WHERE id = ? AND session_version = ?
                """)
                .param(hash)
                .param(userId)
                .param(sessionVersion)
                .update() == 1;
    }

    boolean recoverCoreAdmin(String username, String hash) {
        return jdbc.sql("""
                UPDATE iam_user
                SET password_hash = ?, session_version = session_version + 1
                WHERE username = ?
                  AND namespace_id IN (SELECT id FROM iam_namespace WHERE biz_id IS NULL)
                  AND id IN (
                      SELECT user_id FROM platform_role_grant
                      WHERE role_code = 'GLOBAL_ADMIN'
                  )
                """)
                .param(hash)
                .param(username)
                .update() == 1;
    }

    boolean isPrimaryNamespace(long namespaceId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM iam_namespace WHERE id = ? AND is_primary)
                """)
                .param(namespaceId)
                .query(Boolean.class)
                .single();
    }

    long insertAccount(
            long namespaceId,
            String username,
            String passwordHash,
            Long ownerTenantId) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO iam_user(namespace_id, username, password_hash, owner_tenant_id)
                VALUES (?, ?, ?, ?)
                """)
                .param(namespaceId)
                .param(username)
                .param(passwordHash)
                .param(ownerTenantId)
                .update(keys, "id");
        return keys.getKey().longValue();
    }

    void grantRole(long userId, PlatformRole role) {
        jdbc.sql("INSERT INTO platform_role_grant(user_id, role_code) VALUES (?, ?)")
                .param(userId)
                .param(role.name())
                .update();
    }

    private static Optional<Credentials> credentials(ResultSet rows) throws SQLException {
        if (!rows.next()) {
            return Optional.empty();
        }

        long userId = rows.getLong("id");
        String username = rows.getString("username");
        String hash = rows.getString("password_hash");
        Long bizId = rows.getObject("biz_id", Long.class);
        return Optional.of(new Credentials(
                userId,
                username,
                hash,
                bizId,
                rows.getLong("session_version"),
                roles(rows)));
    }

    private static Optional<CurrentUserProfile> profile(ResultSet rows) throws SQLException {
        if (!rows.next()) {
            return Optional.empty();
        }

        long userId = rows.getLong("id");
        String username = rows.getString("username");
        Long bizId = rows.getObject("biz_id", Long.class);
        String entryName = rows.getString("entry_name");
        return Optional
                .of(new CurrentUserProfile(userId, username, bizId, entryName, roles(rows)));
    }

    private static Optional<Set<PlatformRole>> entryRoles(ResultSet rows) throws SQLException {
        return rows.next() ? Optional.of(roles(rows)) : Optional.empty();
    }

    private static EnumSet<PlatformRole> roles(ResultSet rows) throws SQLException {
        var roles = EnumSet.noneOf(PlatformRole.class);
        do {
            String code = rows.getString("role_code");
            if (code != null) {
                roles.add(PlatformRole.valueOf(code));
            }
        } while (rows.next());
        return roles;
    }
}
