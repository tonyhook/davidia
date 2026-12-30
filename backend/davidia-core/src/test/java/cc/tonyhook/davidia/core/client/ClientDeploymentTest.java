package cc.tonyhook.davidia.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.CreateClientDeployment;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.EditClientDeployment;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.ReplaceWechatAppSecret;
import cc.tonyhook.davidia.core.crypto.SecretCipher;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Client;
import cc.tonyhook.davidia.core.plugin.ClientAccess;
import cc.tonyhook.davidia.core.plugin.ClientPlatform;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import cc.tonyhook.davidia.wechat.WechatService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

class ClientDeploymentTest {
    private record Plugin(PluginDescriptor descriptor,
            List<Client> clients) implements BusinessPlugin {
    }

    private final BusinessFixtures accounts = new BusinessFixtures();
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private BusinessPlugin plugin;
    private HttpServer server;
    private ClientDeploymentController api;
    private JdbcClient jdbc;

    @BeforeEach
    void setup(@TempDir Path dir) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/cgi-bin/stable_token", exchange -> {
            try (exchange) {
                var input = new JsonMapper().readTree(exchange.getRequestBody());
                String response = input.path("secret").asString().equals("bad")
                        ? "{\"errcode\":40125}"
                        : "{\"access_token\":\"sample\",\"expires_in\":7200}";
                exchange.sendResponseHeaders(200, response.length());
                exchange.getResponseBody()
                        .write(response.getBytes(StandardCharsets.UTF_8));
            }
        });
        server.createContext("/sns/jscode2session", exchange -> {
            try (exchange) {
                String query = exchange.getRequestURI().getQuery();
                String visitor = query.contains("secret=next&") ? "new" : "old";
                String response = "{\"openid\":\"" + visitor + "\"}";
                exchange.sendResponseHeaders(200, response.length());
                exchange.getResponseBody()
                        .write(response.getBytes(StandardCharsets.UTF_8));
            }
        });
        server.start();
        var endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort());

        var key = Files.writeString(dir.resolve("key"),
                Base64.getEncoder().encodeToString(new byte[32]));
        context.getEnvironment()
                .getPropertySources()
                .addFirst(
                        new MapPropertySource(
                                "test",
                                Map.of("davidia.secret-key-file", key.toString())));

        accounts.register(context);
        var client = new Client("app", "App", "应用", EnumSet.allOf(ClientPlatform.class));
        plugin = new Plugin(new PluginDescriptor("alpha", "Alpha", "1"), List.of(client));
        context.registerBean(PluginRegistry.class, () -> new PluginRegistry(List.of(plugin)));
        context.registerBean(WechatService.class,
                () -> new WechatService(
                        endpoint,
                        Duration.ofSeconds(2),
                        Duration.ofSeconds(2)));
        context.register(ClientEntriesTest.Security.class,
                SecretCipher.class,
                ClientDeploymentRepository.class,
                ClientDeploymentService.class,
                ClientDeploymentController.class);
        context.refresh();
        jdbc = context.getBean(JdbcClient.class);
        api = context.getBean(ClientDeploymentController.class);

        long alpha = accounts.seedBusiness(1, "alpha", "business-test");
        long beta = accounts.seedBusiness(2, "beta", "business-test");
        jdbc.sql("""
                INSERT INTO tenant_info(id, namespace_id, name)
                VALUES (11, ?, 'A'), (12, ?, 'B'), (21, ?, 'Other')
                """).params(alpha, alpha, beta).update();
        SecurityContextHolder.getContext().setAuthentication(accounts.login("alpha.localhost"));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
        server.stop(0);
    }

    @Test
    void keepsStableKeysAndRollsBackInvalidCoverage() {
        var input = new CreateClientDeployment(
                "app",
                ClientPlatform.IOS,
                "School",
                Set.of(11L, 12L),
                null,
                null);
        var ios = api.create(input, 1L);
        var android = api.create(new CreateClientDeployment(
                "app",
                ClientPlatform.ANDROID,
                "School",
                Set.of(11L),
                null,
                null), 1L);
        assertNotEquals(ios.deploymentKey(), android.deploymentKey());
        assertThrows(ResourceConflictException.class, () -> api.create(input, 1L));
        assertThrows(AccessDeniedException.class, () -> api.list(2L));

        for (var ids : List.of(Set.<Long>of(), Set.of(11L, 21L))) {
            assertThrows(InvalidInputException.class,
                    () -> api.update(ios.id(),
                            new EditClientDeployment("Bad", false, ids, 0L),
                            1L));
        }
        assertEquals(List.of(ios, android), api.list(1L));

        var edit = new EditClientDeployment("New", false, Set.of(12L), 0L);
        var changed = api.update(ios.id(), edit, 1L);
        assertFalse(changed.enabled());
        assertEquals(Set.of(12L), changed.tenantIds());
        assertEquals(ios.deploymentKey(), changed.deploymentKey());
        assertThrows(StaleVersionException.class, () -> api.update(ios.id(), edit, 1L));

        SecurityContextHolder.getContext().setAuthentication(accounts.login("beta.localhost"));
        assertThrows(ResourceNotFoundException.class, () -> api.update(ios.id(), edit, 2L));
        assertTrue(api.list(2L).isEmpty());
    }

    @Test
    void preservesRegistrationsWhenClientSupportIsWithdrawn() {
        var entry = api.create(new CreateClientDeployment(
                "app",
                ClientPlatform.WEB,
                "Site",
                Set.of(11L),
                null,
                null), 1L);
        var other = new ClientDeploymentRepository(
                jdbc,
                new PluginRegistry(List.of()),
                context.getBean(SecretCipher.class));
        assertFalse(other.get(1, entry.id()).available());
        assertTrue(api.list(1L).getFirst().available());
        assertThrows(InvalidInputException.class,
                () -> api.create(new CreateClientDeployment(
                        "unknown",
                        ClientPlatform.WEB,
                        "Site",
                        Set.of(11L),
                        null,
                        null), 1L));
    }

    @Test
    void verifiesBeforeSavingAndNeverReturnsSecrets() {
        assertThrows(InvalidInputException.class, () -> api.create(miniapp("Test", "bad"), 1L));
        assertTrue(api.list(1L).isEmpty());

        var request = miniapp("Test", "original");
        var entry = api.create(request, 1L);
        assertFalse(request.toString().contains("original"));
        assertFalse(new JsonMapper().writeValueAsString(entry).contains("original"));
        assertThrows(ResourceConflictException.class,
                () -> api.create(miniapp("Another", "duplicate"), 1L));
        assertEquals(List.of(entry), api.list(1L));

        assertThrows(InvalidInputException.class,
                () -> api.replaceWechatAppSecret(entry.id(),
                        new ReplaceWechatAppSecret("bad", 0L),
                        1L));
        assertEquals("original", secret(entry.id()));

        var updated = api
                .replaceWechatAppSecret(entry.id(), new ReplaceWechatAppSecret("next", 0L), 1L);
        assertEquals(1L, updated.version());
        assertThrows(StaleVersionException.class,
                () -> api.replaceWechatAppSecret(entry.id(),
                        new ReplaceWechatAppSecret("late", 0L),
                        1L));
        assertEquals("next", secret(entry.id()));
    }

    @Test
    void checksEntryPluginAndDeploymentBeforeOptionalTenantAccess() {
        var entry = api.create(new CreateClientDeployment(
                "app",
                ClientPlatform.WEB,
                "Site",
                Set.of(11L),
                null,
                null), 1L);
        var hosts = new ClientEntries(jdbc);
        hosts.create(1, new ClientEntries.CreateEntry("shared.test"));
        hosts.create(2, new ClientEntries.CreateEntry("other.test"));

        var request = new MockHttpServletRequest();
        var access = new ClientDeploymentAccess(
                request,
                jdbc,
                context.getBean(PluginRegistry.class));

        request.setServerName("SHARED.TEST.");
        assertFalse(access.admit(request, "alpha"));
        request.addHeader("X-Deployment-Key", entry.deploymentKey());
        assertTrue(access.admit(request, "alpha"));
        assertEquals(entry.id(), access.requireClientDeployment(plugin).id());
        assertEquals(List.of(new ClientAccess.Tenant(11, "A")), access.coveredTenants(plugin));
        assertEquals(entry.id(), access.requireClientDeployment(plugin, 11).id());
        assertThrows(AccessDeniedException.class,
                () -> access.requireClientDeployment(plugin, 12));
        assertThrows(AccessDeniedException.class,
                () -> access.requireClientDeployment(plugin, 21));

        BusinessPlugin other = () -> new PluginDescriptor("beta", "Beta", "1");
        assertThrows(AccessDeniedException.class, () -> access.requireClientDeployment(other));

        jdbc.sql("UPDATE tenant_info SET enabled = FALSE WHERE id = 11").update();
        assertTrue(access.admit(request, "alpha"));
        assertTrue(access.coveredTenants(plugin).isEmpty());
        assertThrows(AccessDeniedException.class,
                () -> access.requireClientDeployment(plugin, 11));

        assertFalse(access.admit(request, "beta"));
        request.setServerName("other.test");
        assertFalse(access.admit(request, "alpha"));
        assertThrows(AccessDeniedException.class, () -> access.requireClientDeployment(plugin));

        request.setServerName("shared.test");
        request.addHeader("X-Deployment-Key", entry.deploymentKey());
        assertFalse(access.admit(request, "alpha"));

        request.removeHeader("X-Deployment-Key");
        request.addHeader("X-Deployment-Key", entry.deploymentKey());

        for (String table : List.of("client_entry", "client_deployment", "biz_domain")) {
            jdbc.sql("UPDATE " + table + " SET enabled = FALSE").update();
            assertFalse(access.admit(request, "alpha"));
            jdbc.sql("UPDATE " + table + " SET enabled = TRUE").update();
            assertTrue(access.admit(request, "alpha"));
        }
    }

    @Test
    void suppliesOnlyTheCurrentDeploymentsClientAndReadsRotatedSecrets() {
        var hosts = new ClientEntries(jdbc);
        hosts.create(1, new ClientEntries.CreateEntry("school.test"));
        var entry = api.create(miniapp("School", "first"), 1L);

        var request = new MockHttpServletRequest();
        request.setServerName("school.test");
        request.addHeader("X-Deployment-Key", entry.deploymentKey());
        var access = new ClientDeploymentAccess(
                request,
                jdbc,
                context.getBean(PluginRegistry.class));
        var capability = new ManagedWechatCapability(
                access,
                jdbc,
                context.getBean(SecretCipher.class),
                context.getBean(WechatService.class));
        assertTrue(access.admit(request, "alpha"));
        BusinessPlugin other = () -> new PluginDescriptor("beta", "Beta", "1");
        assertThrows(AccessDeniedException.class,
                () -> capability.bind(other).requireWechatClient());
        var managed = capability.bind(plugin);
        assertEquals("old", managed.requireWechatClient().login("one").openId());

        api.replaceWechatAppSecret(entry.id(), new ReplaceWechatAppSecret("next", 0L), 1L);
        assertEquals("new", managed.requireWechatClient().login("two").openId());

        request.removeHeader("X-Deployment-Key");
        assertFalse(access.admit(request, "alpha"));
        assertThrows(AccessDeniedException.class, () -> managed.requireWechatClient());
    }

    private CreateClientDeployment miniapp(String name, String secret) {
        return new CreateClientDeployment(
                "app",
                ClientPlatform.WECHAT_MINI_PROGRAM,
                name,
                Set.of(11L),
                "wxExample",
                secret);
    }

    private String secret(long id) {
        byte[] bytes = jdbc.sql("""
                SELECT app_secret FROM wechat_credential WHERE deployment_id = ?
                """)
                .param(id)
                .query(byte[].class)
                .single();
        return context.getBean(SecretCipher.class)
                .decrypt(ClientDeploymentRepository.wechatSecretContext(id, "wxExample"),
                        bytes);
    }
}
