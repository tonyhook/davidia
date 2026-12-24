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
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.addavidia.platform.core.entry.EntryFixtures;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class AdminAuthenticationTest {
    private final Pbkdf2PasswordEncoder encoder = Pbkdf2PasswordEncoder
            .defaultsForSpringSecurity_v5_8();
    private UserRepository users;
    private final MockHttpServletRequest request = new MockHttpServletRequest();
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
                    namespace_id BIGINT NOT NULL REFERENCES iam_namespace(id),
                    enabled BOOLEAN DEFAULT TRUE,
                    session_version BIGINT DEFAULT 0,
                    owner_tenant_id BIGINT,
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
        jdbc.sql("CREATE TABLE biz_domain(id BIGINT, name VARCHAR, enabled BOOLEAN)").update();

        EntryFixtures.createEntries(jdbc);
        users = new UserRepository(jdbc);
        access = new EntryAccess(users, EntryFixtures.resolver(jdbc, "localhost"));
        transactions = new TransactionTemplate(new JdbcTransactionManager(dataSource));
    }

    @Test
    void initializesAdminOnlyOnce() {
        new AdminBootstrap(users, encoder, transactions, "first").run(null);
        new AdminBootstrap(users, encoder, transactions, "second").run(null);

        var admin = access.login("localhost", "admin").orElseThrow();
        assertTrue(encoder.matches("first", admin.getPassword()));
        assertEquals(1, admin.getAuthorities().size());
        assertEquals("ROLE_GLOBAL_ADMIN",
                admin.getAuthorities().iterator().next().getAuthority());
        assertFalse(users.findCredentials(17, "admin")
                .orElseThrow()
                .toString()
                .contains(admin.getPassword()));
    }

    @Test
    void initializationParticipatesInTheCallingTransaction() {
        transactions.executeWithoutResult(status -> {
            new AdminBootstrap(users, encoder, transactions, "first").run(null);
            assertTrue(users.findCredentials(17, "admin").isPresent());
            status.setRollbackOnly();
        });

        assertTrue(users.findCredentials(17, "admin").isEmpty());
    }

    @Test
    void rejectsPendingAndUnknownAccounts() {
        assertTrue(
                users.findCredentials(17, "member").orElseThrow().getAuthorities().isEmpty());

        var manager = new ProviderManager(
                new AccountAuthenticationProvider(access, request, encoder));
        for (var username : new String[]{"admin", "unknown"}) {
            assertThrows(BadCredentialsException.class,
                    () -> manager.authenticate(UsernamePasswordAuthenticationToken
                            .unauthenticated(username, "first")));
        }
    }

    @Test
    void globalEntryIgnoresBusinessAdministrationGrants() {
        jdbc.sql("INSERT INTO platform_role_grant VALUES (2,'GLOBAL_ADMIN'),(2,'BIZ_ADMIN')")
                .update();

        var credentials = access.login("localhost", "member").orElseThrow();
        assertEquals(Set.of(PlatformRole.GLOBAL_ADMIN),
                new CurrentUserController(access, new TenantRepository(jdbc))
                        .me(credentials.principal(), request)
                        .platformRoles());
        assertEquals(1, credentials.getAuthorities().size());
        assertTrue(credentials.getAuthorities()
                .contains(new SimpleGrantedAuthority("ROLE_GLOBAL_ADMIN")));
        assertFalse(credentials.getAuthorities()
                .contains(new SimpleGrantedAuthority("ROLE_BIZ_ADMIN")));
    }

    @Test
    void rejectsAnInvalidCoreSessionVersionOrBusinessId() {
        var admin = PlatformRole.GLOBAL_ADMIN.authority();
        for (var principal : List.of(new AccountPrincipal(1, null, 1),
                new AccountPrincipal(1, 1L, 0))) {
            var session = UsernamePasswordAuthenticationToken
                    .authenticated(principal, null, List.of(admin));
            assertFalse(access.roles(session, "localhost").isPresent());
            assertTrue(access.profile(principal, "localhost").isEmpty());
        }
    }

    @Test
    void removingGlobalGrantPreservesOnlyAccountAccess() {
        var session = UsernamePasswordAuthenticationToken.authenticated(
                new AccountPrincipal(1, null, 0),
                null,
                List.of(PlatformRole.GLOBAL_ADMIN.authority()));
        assertTrue(access.roles(session, "LOCALHOST.").isPresent());

        jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = 1").update();
        assertTrue(access.roles(session, "localhost").orElseThrow().isEmpty());

        jdbc.sql("INSERT INTO platform_role_grant VALUES (1, 'GLOBAL_ADMIN')").update();
        jdbc.sql("DELETE FROM platform_entry WHERE host IS NULL").update();
        assertFalse(access.roles(session, "localhost").isPresent());
    }

    @Test
    void restoresCoreRolesFromCurrentGrants() {
        var principal = new AccountPrincipal(1, null, 0);
        var session = UsernamePasswordAuthenticationToken.authenticated(principal,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_OPERATOR")));
        assertEquals(Set.of(PlatformRole.GLOBAL_ADMIN),
                access.roles(session, "localhost").orElseThrow());
    }

    @Test
    void restoresGlobalSessionByIdAfterUsernameChange() throws Exception {
        new AdminBootstrap(users, encoder, transactions, "first").run(null);
        var manager = new ProviderManager(
                new AccountAuthenticationProvider(access, request, encoder));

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
        assertTrue(access.roles(auth, "localhost").isPresent());
        assertFalse(access.roles(auth, "alpha.localhost").isPresent());

        jdbc.sql("UPDATE iam_user SET username = 'renamed' WHERE id = 1").update();
        var controller = new CurrentUserController(access, new TenantRepository(jdbc));
        assertEquals(
                new CurrentUserProfile(
                        1,
                        "renamed",
                        null,
                        "Davidia",
                        Set.of(PlatformRole.GLOBAL_ADMIN)),
                controller.me(principal, request));
        assertTrue(controller.me(new AccountPrincipal(2, null, 0), request)
                .platformRoles()
                .isEmpty());

        jdbc.sql("DELETE FROM platform_role_grant WHERE user_id = 1").update();
        assertTrue(access.roles(auth, "localhost").orElseThrow().isEmpty());
    }

    @Test
    void authorizesOnlyTheHostOfTheAuthenticatedAccount() {
        new AdminBootstrap(users, encoder, transactions, "first").run(null);
        var manager = new ProviderManager(
                new AccountAuthenticationProvider(access, request, encoder));

        var auth = manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("admin", "first"));
        request.setServerName("localhost");
        assertTrue(access.roles(auth, request.getServerName()).isPresent());

        request.setServerName("alpha.localhost");
        assertFalse(access.roles(auth, request.getServerName()).isPresent());
        assertThrows(BadCredentialsException.class,
                () -> manager.authenticate(
                        UsernamePasswordAuthenticationToken.unauthenticated("admin", "first")));
        var controller = new CurrentUserController(access, new TenantRepository(jdbc));
        var principal = (AccountPrincipal) auth.getPrincipal();
        assertThrows(AccessDeniedException.class, () -> controller.me(principal, request));
    }

    @Test
    void rejectsLegacySessionPrincipals() {
        var legacy = UsernamePasswordAuthenticationToken.authenticated("admin",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_GLOBAL_ADMIN")));
        assertFalse(access.roles(legacy, "localhost").isPresent());
    }

    @Test
    void passwordChangesRevokeSessions() {
        users.updatePasswordHash(1, encoder.encode("old-password"));
        var service = new PasswordService(users, encoder);
        var principal = access.login("localhost", "admin").orElseThrow().principal();
        assertThrows(com.addavidia.platform.core.error.InvalidInputException.class,
                () -> service.change(principal, "bad", "new-password"));
        service.change(principal, "old-password", "new-password");
        assertTrue(access.profile(principal, "localhost").isEmpty());
        var changed = access.login("localhost", "admin").orElseThrow();
        assertTrue(encoder.matches("new-password", changed.passwordHash()));
    }

    @Test
    void localRecoveryOnlyResetsCoreAdministratorsAndRevokesSessions() {
        users.updatePasswordHash(1, encoder.encode("old-password"));
        var changed = access.login("localhost", "admin").orElseThrow();
        assertFalse(users.recoverCoreAdmin("member", "ignored"));
        assertTrue(users.recoverCoreAdmin("admin", encoder.encode("recovered-password")));
        assertTrue(access.profile(changed.principal(), "localhost").isEmpty());
        assertTrue(encoder.matches("recovered-password",
                access.login("localhost", "admin").orElseThrow().passwordHash()));
    }
}
