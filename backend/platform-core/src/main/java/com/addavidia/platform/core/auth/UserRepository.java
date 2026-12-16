package com.addavidia.platform.core.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {
    private final JdbcClient jdbc;

    UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Credentials> findGlobalCredentials(String username) {
        return jdbc.sql("""
                SELECT u.id, u.username, u.password_hash, n.biz_id,
                       u.session_version, g.role_code
                FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                LEFT JOIN platform_role_grant g ON g.user_id = u.id
                WHERE n.biz_id IS NULL
                  AND u.enabled AND u.username = ?
                  AND u.password_hash IS NOT NULL
                """)
                .param(username)
                .query(UserRepository::credentials);
    }

    Optional<CurrentUserProfile> findGlobalProfile(long userId, long sessionVersion) {
        return jdbc.sql("""
                SELECT u.id, u.username, g.role_code
                FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                LEFT JOIN platform_role_grant g ON g.user_id = u.id
                WHERE u.id = ? AND u.enabled AND u.session_version = ?
                  AND n.biz_id IS NULL
                """)
                .param(userId)
                .param(sessionVersion)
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

    boolean isPrimaryNamespace(long namespaceId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM iam_namespace WHERE id = ? AND is_primary)
                """)
                .param(namespaceId)
                .query(Boolean.class)
                .single();
    }

    long insertAccount(long namespaceId, String username, String passwordHash) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO iam_user(namespace_id, username, password_hash) VALUES (?,?,?)")
                .param(namespaceId)
                .param(username)
                .param(passwordHash)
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
        long version = rows.getLong("session_version");
        return Optional
                .of(new Credentials(userId, username, hash, bizId, version, roles(rows)));
    }

    private static Optional<CurrentUserProfile> profile(ResultSet rows) throws SQLException {
        if (!rows.next()) {
            return Optional.empty();
        }

        long userId = rows.getLong("id");
        String username = rows.getString("username");
        return Optional.of(new CurrentUserProfile(userId, username, roles(rows)));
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
