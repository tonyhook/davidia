package com.addavidia.platform.core.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.addavidia.platform.core.app.AppClient.Edit;
import com.addavidia.platform.core.app.AppClient.Register;
import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.crypto.SecretCipher;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.error.StaleVersionException;
import com.addavidia.platform.core.wechat.WechatApi;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

class WechatClientTest {
    private final TenantScope scope = new TenantScope(1, 10);
    private final ClientType type = ClientType.WECHAT_MINI_PROGRAM;
    private JdbcClient jdbc;
    private SecretCipher cipher;
    private WechatClientService wechat;
    private AppClientService clients;

    @BeforeEach
    void setup(@TempDir Path dir) throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = JdbcClient.create(db);
        jdbc.sql("CREATE TABLE iam_namespace(id BIGINT PRIMARY KEY,biz_id BIGINT)").update();
        jdbc.sql("CREATE TABLE tenant_info(id BIGINT PRIMARY KEY,namespace_id BIGINT)")
                .update();
        jdbc.sql("INSERT INTO iam_namespace VALUES (11,1)").update();
        jdbc.sql("INSERT INTO tenant_info VALUES (10,11),(20,11)").update();
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V9__tenant_applications.sql"),
                new ClassPathResource("db/migration/core/V10__secret_key_check.sql"))
                .execute(db);
        jdbc.sql("INSERT INTO tenant_app (tenant_id,name) VALUES (10,'A'),(10,'B')").update();

        var key = Files.writeString(dir.resolve("key"),
                Base64.getEncoder().encodeToString(new SecureRandom().generateSeed(32)));
        cipher = new SecretCipher(jdbc, key.toString());
        var apps = new TenantAppService(new TenantAppRepository(jdbc));
        var repository = new AppClientRepository(jdbc);
        var api = new WechatApi() {
            @Override
            public void verify(String appId, String secret) {
                assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
                if (secret.equals("invalid")) {
                    throw new InvalidInputException();
                }
            }
        };
        wechat = new WechatClientService(
                apps,
                repository,
                new WechatClientRepository(jdbc),
                api,
                cipher,
                new TransactionTemplate(new JdbcTransactionManager(db)));
        clients = new AppClientService(apps, repository);
    }

    @Test
    void routesOnlyActiveMiniProgramsAndReusesTheServiceAfterRotation() {
        jdbc.sql("ALTER TABLE tenant_info ADD enabled BOOLEAN DEFAULT TRUE").update();
        jdbc.sql("CREATE TABLE biz_domain (id BIGINT, enabled BOOLEAN)").update();
        jdbc.sql("INSERT INTO biz_domain VALUES (1,TRUE)").update();
        jdbc.sql(
                "CREATE TABLE biz_plugin (biz_id BIGINT,plugin_slug VARCHAR(32),enabled BOOLEAN)")
                .update();
        jdbc.sql("INSERT INTO biz_plugin VALUES (1,'sample',TRUE)").update();

        var access = new WechatMiniProgramAccess(
                new WechatClientRepository(jdbc),
                new WechatApi() {
                    @Override
                    public Identity exchange(String appId, String secret, String code) {
                        assertEquals("wxA", appId);
                        assertEquals(code, secret);
                        return new Identity("open", null);
                    }
                },
                cipher);

        long id = wechat.register(scope, 1, new Register("A", type, "wxA", "first")).id();
        wechat.register(scope, 2, new Register("B", type, "wxB", "other"));

        assertEquals(new AppScope(1, 10, 2), access.resolve("wxB", "sample").route().scope());
        var entry = access.resolve("wxA", "sample");
        assertEquals(new AppScope(1, 10, 1), entry.route().scope());

        var service = entry.wechat();
        assertSame(service,
                access.resolve("wxA", "sample").wechat());
        service.exchange("first");
        wechat.replace(scope, 1, id, "second");
        service.exchange("second");

        assertThrows(ResourceNotFoundException.class, () -> access.resolve("wxA", "other"));
        assertThrows(ResourceNotFoundException.class, () -> access.resolve("wxC", "sample"));

        for (String table : List
                .of("biz_domain", "biz_plugin", "tenant_info", "tenant_app", "app_client")) {
            jdbc.sql("UPDATE " + table + " SET enabled=FALSE").update();
            assertThrows(ResourceNotFoundException.class,
                    () -> access.resolve("wxA", "sample"));
            jdbc.sql("UPDATE " + table + " SET enabled=TRUE").update();
        }

        jdbc.sql("UPDATE app_client SET client_type='WECHAT_SERVICE_ACCOUNT'").update();
        assertThrows(ResourceNotFoundException.class, () -> access.resolve("wxA", "sample"));
        assertThrows(ResourceNotFoundException.class, () -> service.exchange("second"));
    }

    @Test
    void failedRegistrationLeavesNoOrphanAndNoSecretInResponses() {
        var input = new Register("A", type, "wxA", "sensitive");
        var client = wechat.register(scope, 1, input);
        assertFalse(input.toString().contains("sensitive"));
        assertFalse(client.toString().contains("sensitive"));
        assertEquals("sensitive", secret());
        assertThrows(DuplicateKeyException.class, () -> wechat.register(scope, 2, input));
        assertThrows(InvalidInputException.class,
                () -> wechat.register(scope, 2, new Register("B", type, "wxB", "invalid")));
        assertEquals(1,
                jdbc.sql("SELECT COUNT(*) FROM app_client").query(Integer.class).single());
    }

    @Test
    void checksFullOwnershipAndRetainsSecretsAndVersions() {
        long id = wechat.register(scope, 1, new Register("A", type, "wxA", "original")).id();
        assertThrows(ResourceNotFoundException.class,
                () -> wechat.replace(scope, 2, id, "wrong"));
        assertThrows(ResourceNotFoundException.class,
                () -> clients.list(new TenantScope(1, 20), 1));
        assertThrows(ResourceNotFoundException.class,
                () -> clients
                        .update(new TenantScope(2, 10), 1, id, new Edit("B", type, false, 0L)));
        assertThrows(InvalidInputException.class,
                () -> wechat.replace(scope, 1, id, "invalid"));
        assertEquals("original", secret());
        wechat.replace(scope, 1, id, "replacement");
        var corrected = ClientType.WECHAT_SERVICE_ACCOUNT;
        assertThrows(InvalidInputException.class,
                () -> clients.update(scope, 1, id, new Edit("B", corrected, true, null)));
        var old = clients.update(scope, 1, id, new Edit("B", corrected, true, 0L));
        var disabled = clients.update(scope,
                1,
                id,
                new Edit("B", corrected, false, old.version()));
        assertEquals(2, disabled.version());
        assertThrows(StaleVersionException.class,
                () -> clients.update(scope,
                        1,
                        id,
                        new Edit("Renamed", corrected, old.enabled(), old.version())));
        assertEquals(disabled, clients.list(scope, 1).getFirst());

        var saved = clients.update(scope,
                1,
                id,
                new Edit("B", corrected, false, disabled.version()));
        clients.update(scope, 1, id, new Edit("B", corrected, true, saved.version()));
        assertEquals(1,
                jdbc.sql("SELECT session_version FROM app_client")
                        .query(Integer.class)
                        .single());
        assertEquals("replacement", secret());
        assertEquals(new AppClient(id, "B", corrected, true, "wxA", 4),
                clients.list(scope, 1).getFirst());
    }

    private String secret() {
        return cipher.decrypt("wxA",
                jdbc.sql("SELECT app_secret FROM wechat_client").query(byte[].class).single());
    }
}
