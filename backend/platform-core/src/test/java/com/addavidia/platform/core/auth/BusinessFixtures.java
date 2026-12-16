package com.addavidia.platform.core.auth;

import java.util.UUID;

import com.addavidia.platform.core.entry.EntryFixtures;
import com.addavidia.platform.core.entry.EntryRepository;
import com.addavidia.platform.core.entry.NamespaceRepository;
import org.h2.jdbcx.JdbcDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

final class BusinessFixtures {
    private final JdbcDataSource db = new JdbcDataSource();
    private final Pbkdf2PasswordEncoder encoder = Pbkdf2PasswordEncoder
            .defaultsForSpringSecurity_v5_8();
    final JdbcClient jdbc;
    final EntryAccess access;

    BusinessFixtures() {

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
                    UNIQUE (namespace_id,username))
                """).update();

        jdbc.sql("""
                CREATE TABLE platform_role_grant (
                    user_id BIGINT NOT NULL REFERENCES iam_user(id),
                    role_code VARCHAR(64) NOT NULL,
                    PRIMARY KEY (user_id, role_code)
                )
                """).update();

        EntryFixtures.createEntries(jdbc);
        access = new EntryAccess(
                new UserRepository(jdbc),
                EntryFixtures.resolver(jdbc, "localhost"));
    }

    Authentication login(String host) {
        return login(host, "business-test");
    }

    Authentication login(String host, String password) {
        var request = new MockHttpServletRequest();
        request.setServerName(host);
        var manager = new ProviderManager(
                new AccountAuthenticationProvider(access, request, encoder));
        return manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("admin", password));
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
        new AccountProvisioner(new UserRepository(jdbc), encoder)
                .createBusinessAdmin(namespaceId, "admin", password);
        return namespaceId;
    }
}
