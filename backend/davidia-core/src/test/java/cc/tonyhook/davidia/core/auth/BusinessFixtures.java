package cc.tonyhook.davidia.core.auth;

import java.util.List;
import java.util.UUID;

import cc.tonyhook.davidia.core.entry.EntryFixtures;
import cc.tonyhook.davidia.core.entry.EntryRepository;
import cc.tonyhook.davidia.core.entry.EntryResolver;
import cc.tonyhook.davidia.core.entry.NamespaceRepository;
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
                        CREATE TABLE biz_domain(id BIGINT AUTO_INCREMENT PRIMARY KEY,plugin_slug VARCHAR UNIQUE,
                            name VARCHAR,description VARCHAR,enabled BOOLEAN DEFAULT TRUE,
                            version BIGINT NOT NULL DEFAULT 0, session_version BIGINT NOT NULL DEFAULT 0)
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
                    version BIGINT NOT NULL DEFAULT 0, session_version BIGINT DEFAULT 0,
                    UNIQUE (namespace_id,username), UNIQUE (namespace_id,id))
                """).update();

        jdbc.sql("""
                CREATE TABLE platform_role_grant (
                    user_id BIGINT NOT NULL REFERENCES iam_user(id),
                    role_code VARCHAR(64) NOT NULL,
                    PRIMARY KEY (user_id, role_code)
                )
                """).update();

        new ResourceDatabasePopulator(
                new ClassPathResource(
                        "db/migration/core/V5__tenant_provisioning.sql"),
                new ClassPathResource("db/migration/core/V6__tenant_packages.sql"),
                new ClassPathResource("db/migration/core/V7__roles_and_groups.sql"),
                new ClassPathResource("db/migration/core/V8__role_grants.sql"),
                new ClassPathResource("db/migration/core/V9__tenant_invitations.sql"),
                new ClassPathResource("db/migration/core/V10__client_entry.sql"),
                new ClassPathResource("db/migration/core/V11__secret_key_check.sql"),
                new ClassPathResource("db/migration/core/V12__client_deployment.sql"))
                .execute(db);
        EntryFixtures.createEntries(jdbc);
        access = new EntryAccess(
                new UserRepository(jdbc),
                EntryFixtures.resolver(jdbc, "localhost", "alpha", "beta"));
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

    public long seedBusiness(long bizId, String name, String password) {
        jdbc.sql("INSERT INTO biz_domain(id, plugin_slug, name) VALUES (?, ?, ?)")
                .param(bizId)
                .param(name)
                .param(name)
                .update();

        var entries = new EntryRepository(jdbc);
        long namespaceId = new NamespaceRepository(jdbc).insertPrimaryNamespace(bizId);
        entries.insertEntry(namespaceId, name + ".localhost");

        new AccountProvisioner(new UserRepository(jdbc), encoder)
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

    public void register(AnnotationConfigApplicationContext context) {
        context.register(AccountProvisioner.class,
                EntryRepository.class,
                NamespaceRepository.class,
                UserRepository.class);

        context.registerBean(EntryResolver.class,
                () -> EntryFixtures.resolver(jdbc, "localhost", "alpha", "beta"));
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
                new AccountPrincipal(1, null, 0, 0),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_GLOBAL_ADMIN")));
        SecurityContextHolder.getContext().setAuthentication(session);
    }
}
