package com.addavidia.platform.core.auth;

import java.util.List;
import java.util.UUID;

import com.addavidia.platform.core.entry.EntryFixtures;
import com.addavidia.platform.core.entry.EntryRepository;
import com.addavidia.platform.core.entry.EntryResolver;
import com.addavidia.platform.core.entry.NamespaceRepository;
import org.h2.jdbcx.JdbcDataSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

public final class BusinessFixtures {
    private final JdbcDataSource db = new JdbcDataSource();
    private final Pbkdf2PasswordEncoder encoder = Pbkdf2PasswordEncoder
            .defaultsForSpringSecurity_v5_8();
    final JdbcClient jdbc;
    final EntryAccess access;

    public BusinessFixtures() {
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = JdbcClient.create(db);

        jdbc.sql(
                """
                        CREATE TABLE biz_domain(id BIGINT AUTO_INCREMENT PRIMARY KEY,code VARCHAR UNIQUE,
                            name VARCHAR,description VARCHAR,enabled BOOLEAN DEFAULT TRUE,
                            version BIGINT NOT NULL DEFAULT 0)
                        """)
                .update();
        jdbc.sql(
                """
                        CREATE TABLE iam_namespace(id BIGINT AUTO_INCREMENT PRIMARY KEY,
                            biz_id BIGINT REFERENCES biz_domain(id), is_primary BOOLEAN NOT NULL DEFAULT FALSE,
                            primary_biz BIGINT GENERATED ALWAYS AS (CASE WHEN is_primary THEN biz_id END) UNIQUE,
                            UNIQUE (biz_id, id))
                        """)
                .update();
        jdbc.sql("INSERT INTO iam_namespace(biz_id) VALUES (NULL)").update();

        jdbc.sql("""
                CREATE TABLE iam_user(id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    namespace_id BIGINT NOT NULL REFERENCES iam_namespace(id),
                    username VARCHAR,password_hash VARCHAR,
                    enabled BOOLEAN DEFAULT TRUE,
                    session_version BIGINT DEFAULT 0,
                    owner_tenant_id BIGINT,
                    UNIQUE (namespace_id, username),
                    UNIQUE (namespace_id, id))
                """).update();

        jdbc.sql("""
                CREATE TABLE platform_role_grant (
                    user_id BIGINT NOT NULL REFERENCES iam_user(id),
                    role_code VARCHAR(64) NOT NULL,
                    PRIMARY KEY (user_id, role_code)
                )
                """).update();

        jdbc.sql(
                """
                        CREATE TABLE tenant_info(
                            id BIGINT AUTO_INCREMENT PRIMARY KEY, namespace_id BIGINT NOT NULL REFERENCES iam_namespace(id),
                            UNIQUE(namespace_id, id),
                            name VARCHAR, enabled BOOLEAN NOT NULL DEFAULT TRUE,
                            version BIGINT NOT NULL DEFAULT 0)
                        """)
                .update();
        jdbc.sql(
                """
                        CREATE TABLE tenant_member(
                            id BIGINT AUTO_INCREMENT PRIMARY KEY,
                            tenant_id BIGINT NOT NULL REFERENCES tenant_info(id),
                            user_id BIGINT NOT NULL REFERENCES iam_user(id),
                            namespace_id BIGINT NOT NULL,
                            enabled BOOLEAN NOT NULL DEFAULT TRUE,
                            FOREIGN KEY (namespace_id, tenant_id) REFERENCES tenant_info(namespace_id, id),
                            FOREIGN KEY (namespace_id, user_id) REFERENCES iam_user(namespace_id, id),
                            UNIQUE (tenant_id, user_id))
                        """)
                .update();

        EntryFixtures.createEntries(jdbc);
        access = new EntryAccess(
                new UserRepository(jdbc),
                EntryFixtures.resolver(jdbc, "localhost"));
    }

    javax.sql.DataSource jdbcDataSource() {
        return db;
    }

    void installTenantAuthorization() {
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V4__business_plugins.sql"),
                new ClassPathResource("db/migration/core/V6__tenant_authorization.sql"))
                .execute(db);
    }

    public Authentication login(String host) {
        return login(host, "business-test");
    }

    Authentication login(String host, String password) {
        return login(host, "admin", password);
    }

    Authentication login(String host, String username, String password) {
        var request = new MockHttpServletRequest();
        request.setServerName(host);
        var manager = new ProviderManager(
                new AccountAuthenticationProvider(access, request, encoder));
        return manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(username, password));
    }

    long seedBusiness(long bizId, String name, String password) {
        jdbc.sql("INSERT INTO biz_domain(id, code, name) VALUES (?, ?, ?)")
                .param(bizId)
                .param(name)
                .param(name)
                .update();

        var entries = new EntryRepository(jdbc);
        long namespaceId = new NamespaceRepository(jdbc).insertPrimaryNamespace(bizId);
        entries.insertEntry(namespaceId, name + ".localhost");
        new AccountProvisioner(new UserRepository(jdbc), new TenantRepository(jdbc), encoder)
                .createBusinessAdmin(namespaceId, "admin", password);
        return namespaceId;
    }

    public long addEntry(long bizId, String host) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO iam_namespace(biz_id) VALUES (?)")
                .param(bizId)
                .update(keys, "id");
        long namespaceId = keys.getKey().longValue();
        new EntryRepository(jdbc).insertEntry(namespaceId, host);
        return namespaceId;
    }

    long seedAccount(long namespaceId, String username) {
        return new UserRepository(jdbc)
                .insertAccount(namespaceId, username, encoder.encode("business-test"), null);
    }

    long addMembership(long bizId, long userId) {
        long namespaceId = new TenantRepository(jdbc).findEntries(bizId)
                .getFirst()
                .namespaceId();
        return addNamespaceMembership(namespaceId, userId);
    }

    long addNamespaceMembership(long namespaceId, long userId) {
        long tenantId = new TenantRepository(jdbc).insert(namespaceId, "First");
        jdbc.sql("INSERT INTO tenant_member(namespace_id, tenant_id, user_id) VALUES (?, ?, ?)")
                .param(namespaceId)
                .param(tenantId)
                .param(userId)
                .update();
        return tenantId;
    }

    public void register(AnnotationConfigApplicationContext context) {
        context.register(AccountProvisioner.class,
                EntryRepository.class,
                NamespaceRepository.class,
                UserRepository.class,
                TenantRepository.class);
        context.registerBean(EntryResolver.class,
                () -> EntryFixtures.resolver(jdbc, "localhost"));
        context.registerBean(JdbcClient.class, () -> jdbc);
        context.registerBean(EntryAccess.class, () -> access);
        context.registerBean(Pbkdf2PasswordEncoder.class, () -> encoder);
        context.registerBean(JdbcTransactionManager.class,
                () -> new JdbcTransactionManager(db));
    }

    public boolean allowed(Authentication session, String host) {
        return access.roles(session, host).isPresent();
    }

    public boolean canLogin(String host) {
        return access.login(host, "admin").isPresent();
    }

    public void businessAdminWithGlobalRole() {
        long namespaceId = seedBusiness(1, "alpha", "business-test");
        jdbc.sql("""
                INSERT INTO platform_role_grant
                SELECT id, 'GLOBAL_ADMIN' FROM iam_user WHERE namespace_id = ?
                """)
                .param(namespaceId)
                .update();
        SecurityContextHolder.getContext().setAuthentication(login("alpha.localhost"));
    }

    public void global() {
        var session = UsernamePasswordAuthenticationToken.authenticated(
                new AccountPrincipal(1, null, 0),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_GLOBAL_ADMIN")));
        SecurityContextHolder.getContext().setAuthentication(session);
    }
}
