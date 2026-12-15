package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class AdminAuthenticationTest {
    private final Pbkdf2PasswordEncoder encoder = Pbkdf2PasswordEncoder
            .defaultsForSpringSecurity_v5_8();
    private UserRepository users;
    private UserService service;
    private TransactionTemplate transactions;

    @BeforeEach
    void setUp() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = JdbcClient.create(dataSource);
        jdbc.sql("""
                CREATE TABLE iam_user (
                    id BIGINT PRIMARY KEY,
                    username VARCHAR(64) UNIQUE,
                    password_hash VARCHAR(255),
                    is_super_admin BOOLEAN NOT NULL
                )
                """).update();
        jdbc.sql("""
                INSERT INTO iam_user VALUES
                    (1, 'admin', NULL, TRUE),
                    (2, 'member', 'unused', FALSE)
                """).update();
        users = new UserRepository(jdbc);
        service = new UserService(users);
        transactions = new TransactionTemplate(new JdbcTransactionManager(dataSource));
    }

    @Test
    void initializesAdminOnlyOnce() {
        new AdminBootstrap(users, encoder, transactions, "first").run(null);
        new AdminBootstrap(users, encoder, transactions, "second").run(null);

        var admin = service.loadUserByUsername("admin");
        assertTrue(encoder.matches("first", admin.getPassword()));
        assertEquals(1, admin.getAuthorities().size());
        assertEquals("ROLE_GLOBAL_ADMIN", admin.getAuthorities().iterator().next().getAuthority());
        assertFalse(
                users.findAdminCredentials("admin").orElseThrow().toString()
                        .contains(admin.getPassword()));
    }

    @Test
    void rejectsPendingUnknownAndNonAdminAccounts() {
        for (var username : new String[]{"admin", "unknown", "member"}) {
            assertThrows(
                    UsernameNotFoundException.class,
                    () -> service.loadUserByUsername(username));
        }
    }

    @Test
    void returnsOnlyTheCurrentUsersProfile() {
        var controller = new CurrentUserController(service);
        assertEquals(new CurrentUserProfile(1, "admin", true), controller.me(() -> "admin"));
        assertEquals(new CurrentUserProfile(2, "member", false), controller.me(() -> "member"));
    }

    @Test
    void initializationParticipatesInTheCallingTransaction() {
        transactions.executeWithoutResult(status -> {
            new AdminBootstrap(users, encoder, transactions, "first").run(null);
            assertTrue(users.findAdminCredentials("admin").isPresent());
            status.setRollbackOnly();
        });
        assertTrue(users.findAdminCredentials("admin").isEmpty());
    }
}
