package cc.tonyhook.davidia.core.auth;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {
    private final JdbcClient jdbc;

    UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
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
                .param("GLOBAL_ADMIN")
                .query(Long.class)
                .optional();
    }

    void updatePasswordHash(long id, String passwordHash) {
        jdbc.sql("""
                UPDATE iam_user SET password_hash = ?, session_version = session_version + 1
                WHERE id = ?
                """)
                .param(passwordHash)
                .param(id)
                .update();
    }

}
