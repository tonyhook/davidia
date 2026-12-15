package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Set;
import java.util.UUID;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class AdminAuthenticationTest {
    private final Pbkdf2PasswordEncoder encoder = Pbkdf2PasswordEncoder
            .defaultsForSpringSecurity_v5_8();
    private UserRepository users;
    private EntryAccess access;
    private JdbcClient jdbc;
    private TransactionTemplate transactions;

    @BeforeEach
    void setUp() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = JdbcClient.create(dataSource);

        jdbc.sql(
                "CREATE TABLE iam_namespace(id BIGINT PRIMARY KEY, biz_id BIGINT, is_primary BOOLEAN)")
                .update();
        jdbc.sql("INSERT INTO iam_namespace VALUES (17, NULL, FALSE)").update();
        jdbc.sql("""
                CREATE TABLE iam_user (
                    id BIGINT PRIMARY KEY,
                    username VARCHAR(64),
                    password_hash VARCHAR(255),
                    enabled BOOLEAN DEFAULT TRUE,
                    session_version BIGINT DEFAULT 0,
                    namespace_id BIGINT NOT NULL REFERENCES iam_namespace(id),
                    UNIQUE (namespace_id, username)
                )
                """).update();
        jdbc.sql("""
                INSERT INTO iam_user (id, username, password_hash, namespace_id) VALUES
                    (1, 'admin', NULL, 17),
                    (2, 'member', 'unused', 17)
                """).update();
        jdbc.sql("""
                CREATE TABLE platform_role_grant (
                    user_id BIGINT NOT NULL REFERENCES iam_user(id),
                    role_code VARCHAR(64) NOT NULL,
                    PRIMARY KEY (user_id, role_code)
                )
                """).update();

        jdbc.sql("INSERT INTO platform_role_grant VALUES (1, 'GLOBAL_ADMIN')").update();
        users = new UserRepository(jdbc);
        access = new EntryAccess(users);
        transactions = new TransactionTemplate(new JdbcTransactionManager(dataSource));
    }

    @Test
    void initializesAdminOnlyOnce() {
        new AdminBootstrap(users, encoder, transactions, "first").run(null);
        new AdminBootstrap(users, encoder, transactions, "second").run(null);

        var admin = access.login("admin").orElseThrow();
        assertTrue(encoder.matches("first", admin.getPassword()));
        assertEquals(1, admin.getAuthorities().size());
        assertEquals("ROLE_GLOBAL_ADMIN",
                admin.getAuthorities().iterator().next().getAuthority());
        assertFalse(users.findGlobalCredentials("admin")
                .orElseThrow()
                .toString()
                .contains(admin.getPassword()));
    }

    @Test
    void initializationParticipatesInTheCallingTransaction() {
        transactions.executeWithoutResult(status -> {
            new AdminBootstrap(users, encoder, transactions, "first").run(null);
            assertTrue(users.findGlobalCredentials("admin").isPresent());
            status.setRollbackOnly();
        });
        assertTrue(users.findGlobalCredentials("admin").isEmpty());
    }

    @Test
    void rejectsPendingAndUnknownAccounts() {
        assertTrue(
                users.findGlobalCredentials("member").orElseThrow().getAuthorities().isEmpty());
        var manager = new ProviderManager(new AccountAuthenticationProvider(access, encoder));
        for (var username : new String[]{"admin", "unknown"}) {
            assertThrows(BadCredentialsException.class,
                    () -> manager.authenticate(UsernamePasswordAuthenticationToken
                            .unauthenticated(username, "first")));
        }
    }

    @Test
    void restoresGlobalSessionByIdAfterUsernameChange() throws Exception {
        new AdminBootstrap(users, encoder, transactions, "first").run(null);
        var manager = new ProviderManager(new AccountAuthenticationProvider(access, encoder));

        assertThrows(BadCredentialsException.class,
                () -> manager.authenticate(
                        UsernamePasswordAuthenticationToken.unauthenticated("admin", "wrong")));

        var auth = manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("admin", "first"));
        assertNull(auth.getCredentials());

        var bytes = new ByteArrayOutputStream();
        try (var output = new ObjectOutputStream(bytes)) {
            output.writeObject(auth);
        }
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            auth = (Authentication) input.readObject();
        }

        var principal = (AccountPrincipal) auth.getPrincipal();
        assertEquals(new AccountPrincipal(1, null, 0), principal);
        assertEquals("1", auth.getName());

        jdbc.sql("UPDATE iam_user SET username = 'renamed' WHERE id = 1").update();
        var controller = new CurrentUserController(access);
        assertEquals(new CurrentUserProfile(1, "renamed", Set.of(PlatformRole.GLOBAL_ADMIN)),
                controller.me(principal));
        assertTrue(controller.me(new AccountPrincipal(2, null, 0)).platformRoles().isEmpty());

        jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = 1").update();
        assertTrue(controller.me(principal).platformRoles().isEmpty());
    }
}
