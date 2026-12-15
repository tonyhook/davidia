package com.addavidia.platform.core.auth;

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
                SELECT id FROM iam_user
                WHERE username = 'admin' AND is_super_admin = TRUE AND password_hash IS NULL
                FOR UPDATE
                """).query(Long.class).optional();
    }

    void updatePasswordHash(long id, String passwordHash) {
        jdbc.sql("UPDATE iam_user SET password_hash = ? WHERE id = ?").param(passwordHash).param(id)
                .update();
    }

    Optional<AdminCredentials> findAdminCredentials(String username) {
        return jdbc.sql("""
                SELECT username, password_hash FROM iam_user
                WHERE username = ? AND is_super_admin = TRUE AND password_hash IS NOT NULL
                """).param(username).query(AdminCredentials.class).optional();
    }

    CurrentUserProfile getProfile(String username) {
        return jdbc.sql("""
                SELECT id, username, is_super_admin AS super_admin
                FROM iam_user WHERE username = ?
                """).param(username).query(CurrentUserProfile.class).single();
    }
}
