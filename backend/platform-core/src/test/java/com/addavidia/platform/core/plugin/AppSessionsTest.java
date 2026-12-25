package com.addavidia.platform.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import com.addavidia.platform.core.app.AppRoute;
import com.addavidia.platform.core.app.AppScope;
import com.addavidia.platform.core.app.AppSession;
import com.addavidia.platform.core.app.AppSessionAdmin;
import com.addavidia.platform.core.app.AppSessions;
import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.sample.FixturePlugin;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

class AppSessionsTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "DAVIDIA_TEST_REDIS_PORT", matches = "[0-9]+")
    void isolatesClientsPluginsAndVersionsAndRevokesAcrossClients() {
        var factory = new LettuceConnectionFactory(
                "127.0.0.1",
                Integer.parseInt(System.getenv("DAVIDIA_TEST_REDIS_PORT")));
        factory.afterPropertiesSet();

        try {
            var redis = new StringRedisTemplate(factory);
            String slug = "p" + UUID.randomUUID().toString().substring(0, 8);
            var scope = new AppScope(1, 2, 3);
            var a = new AppRoute(scope, 1, 0, 0);
            var b = new AppRoute(scope, 2, 0, 0);
            var first = new AppSessions(redis, a, slug, null, 60);
            var second = new AppSessions(redis, b, slug, null, 60);

            var session = new AppSession("id", "subject", "opaque");
            String one = first.create(session);
            String two = second.create(session);
            assertEquals(session,
                    new AppSessions(redis, a, slug, one, 60).current().orElseThrow());

            for (var route : List.of(b,
                    new AppRoute(scope, 1, 1, 0),
                    new AppRoute(scope, 1, 0, 1),
                    new AppRoute(new AppScope(1, 2, 4), 1, 0, 0))) {
                assertTrue(
                        new AppSessions(redis, route, slug, one, 60).current().isEmpty());
            }
            assertTrue(new AppSessions(redis, a, "other", one, 60).current().isEmpty());

            first.revokeByIdentifier("id");
            assertTrue(new AppSessions(redis, a, slug, one, 60).current().isEmpty());
            assertTrue(new AppSessions(redis, b, slug, two, 60).current().isPresent());

            one = first.create(session);
            var admin = sessionAdmin(redis, slug);
            assertThrows(ResourceNotFoundException.class,
                    () -> admin.revokeBySubject(
                            new TenantScope(1, 99),
                            3,
                            FixturePlugin.class,
                            "subject"));
            assertTrue(new AppSessions(redis, a, slug, one, 60).current().isPresent());

            admin.revokeBySubject(new TenantScope(1, 2), 3, FixturePlugin.class, "subject");
            assertTrue(new AppSessions(redis, a, slug, one, 60).current().isEmpty());
            assertTrue(new AppSessions(redis, b, slug, two, 60).current().isEmpty());
        } finally {
            factory.destroy();
        }
    }

    private AppSessionAdmin sessionAdmin(StringRedisTemplate redis, String slug) {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        var jdbc = JdbcClient.create(db);

        jdbc.sql("CREATE TABLE iam_namespace(id BIGINT, biz_id BIGINT)").update();
        jdbc.sql("CREATE TABLE tenant_info(id BIGINT, namespace_id BIGINT)").update();
        jdbc.sql("CREATE TABLE tenant_app(id BIGINT, tenant_id BIGINT, session_version BIGINT)")
                .update();
        jdbc.sql("INSERT INTO iam_namespace VALUES (10,1)").update();
        jdbc.sql("INSERT INTO tenant_info VALUES (2,10)").update();
        jdbc.sql("INSERT INTO tenant_app VALUES (3,2,0)").update();

        var plugin = new FixturePlugin(new PluginDescriptor(slug, "Sample", "1"), List.of());
        var plugins = new PluginRegistry(List.of(plugin));
        return new AppSessionAdmin(plugins, jdbc, redis);
    }
}
