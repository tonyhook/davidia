package cc.tonyhook.davidia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import cc.tonyhook.davidia.alpha.AlphaPlugin;
import cc.tonyhook.davidia.alpha.Consumer;
import cc.tonyhook.davidia.beta.BetaPlugin;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.BusinessRestController;
import cc.tonyhook.davidia.slow.SlowPlugin;
import cc.tonyhook.davidia.wechat.WechatService;
import jakarta.servlet.http.MappingMatch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletMapping;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.FrameworkServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class PluginWebConfigurationTest {
    @TempDir
    Path config;

    private MockEnvironment pluginEnvironment() {
        return new MockEnvironment().withProperty("davidia.plugin-config-directory",
                config.toString());
    }

    @BeforeEach
    void configurePlugins() throws Exception {
        // These fixtures share the host's class loader and the test's embedded database.
        var settings = Map.of("alpha", "one", "beta", "two", "slow", "three");
        for (var entry : settings.entrySet()) {
            Files.writeString(config.resolve(entry.getKey() + ".yml"),
                    """
                            app.server: %s
                            spring.autoconfigure.exclude:
                              - cc.tonyhook.davidia.PlatformAutoConfiguration
                              - org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration
                            """
                            .formatted(entry.getValue()));
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class Web {
    }

    @Configuration(proxyBeanMethods = false)
    @Import({AlphaPlugin.class, BetaPlugin.class})
    static class Declarations {
    }

    @RestController
    static class Unmanaged {
        @GetMapping("/records")
        void records() {
        }
    }

    @BusinessRestController
    static class Foreign {
        @GetMapping("/api/biz/beta/records")
        void records() {
        }
    }

    @Test
    void importingDeclarationsLeavesControllersJobsAndLibrariesOutsideTheHost() {
        try (var host = new AnnotationConfigApplicationContext(Declarations.class)) {
            assertEquals(2, host.getBeansOfType(BusinessPlugin.class).size());
            assertTrue(host.getBeansWithAnnotation(RestController.class).isEmpty());
            assertTrue(host.getBeansOfType(WechatService.class).isEmpty());
            assertTrue(host.getBeansOfType(SlowPlugin.class).isEmpty());
        }
    }

    @Test
    void mountsIdenticalRelativePathsUnderTheirOwners() throws Exception {
        var host = new MockServletContext();
        var web = new PluginWebConfiguration(List.of(new AlphaPlugin(), new BetaPlugin()));
        var alpha = web.servlets().getFirst();
        var beta = web.servlets().getLast();
        alpha.init(new MockServletConfig(host, "plugin-alpha"));
        beta.init(new MockServletConfig(host, "plugin-beta"));
        try {
            assertEquals(503, request(alpha, "/api/biz/alpha").getStatus());
            start(alpha);
            assertEquals("alpha", request(alpha, "/api/biz/alpha").getContentAsString());
            assertEquals("consumer", request(alpha, "/api/client/alpha").getContentAsString());
            assertEquals(503, request(beta, "/api/biz/beta").getStatus());
            start(beta);
            assertEquals("beta", request(beta, "/api/biz/beta").getContentAsString());
            assertEquals(404, request(beta, "/api/client/beta").getStatus());
            assertEquals(422, request(alpha, "/api/client/alpha", "invalid").getStatus());
            assertEquals(403, request(alpha, "/api/client/alpha", "denied").getStatus());
            assertEquals("one", context(alpha).getEnvironment().getProperty("app.server"));
            assertEquals("two", context(beta).getEnvironment().getProperty("app.server"));
            assertNotSame(context(alpha).getBean(WechatService.class),
                    context(beta).getBean(WechatService.class));
            var betaContext = context(beta);
            beta.destroy();
            assertFalse(betaContext.isActive());
            assertTrue(context(alpha).isActive());
        } finally {
            beta.destroy();
            alpha.destroy();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @Timeout(30)
    void otherPluginsOpenWhileTheFirstRunnerWaitsOrFails(boolean fail) throws Exception {
        var host = new MockServletContext();
        var plugin = new SlowPlugin();
        plugin.fail = fail;
        var web = new PluginWebConfiguration(List.of(plugin, new BetaPlugin()));
        var slow = web.servlets().getFirst();
        var beta = web.servlets().getLast();
        slow.init(new MockServletConfig(host, "plugin-slow"));
        beta.init(new MockServletConfig(host, "plugin-beta"));
        var runtime = new PluginRuntime(
                List.of(slow, beta),
                pluginEnvironment(),
                owner -> Map.of());
        try {
            runtime.start();
            assertTrue(plugin.running.await(10, TimeUnit.SECONDS));
            assertTrue(plugin.scheduled.await(10, TimeUnit.SECONDS));
            awaitOpen(beta, "/api/biz/beta");
            assertEquals(503, request(slow, "/api/biz/slow").getStatus());
            assertEquals(1, plugin.ready.getCount());
            plugin.release.countDown();
            if (fail) {
                assertTrue(plugin.closed.await(10, TimeUnit.SECONDS));
                assertEquals(1, plugin.ready.getCount());
                assertEquals(503, request(slow, "/api/biz/slow").getStatus());
            } else {
                assertTrue(plugin.ready.await(10, TimeUnit.SECONDS));
                awaitOpen(slow, "/api/biz/slow");
            }
            assertEquals("beta", request(beta, "/api/biz/beta").getContentAsString());
        } finally {
            plugin.release.countDown();
            runtime.stop();
            slow.destroy();
            beta.destroy();
        }
        assertEquals(1, plugin.owned.get());
        assertEquals(0, plugin.borrowed.get());
        plugin.close();
        assertEquals(1, plugin.borrowed.get());
    }

    @Test
    @Timeout(15)
    void interruptsUnfinishedStartupBeforeReturningResourcesToTheHost() throws Exception {
        var plugin = new SlowPlugin();
        var slow = new PluginWebConfiguration(List.of(plugin)).servlets().getFirst();
        slow.init(new MockServletConfig(new MockServletContext(), "plugin-slow"));
        var runtime = new PluginRuntime(
                List.of(slow),
                pluginEnvironment(),
                owner -> Map.of());
        try {
            runtime.start();
            assertTrue(plugin.running.await(10, TimeUnit.SECONDS));
        } finally {
            runtime.stop();
        }
        assertEquals(1, plugin.owned.get());
        assertEquals(0, plugin.borrowed.get());
        assertEquals(1, plugin.ready.getCount());
        assertEquals(503, request(slow, "/api/biz/slow").getStatus());
    }

    @Test
    void rejectsOverlappingScanRoots() {
        assertThrows(IllegalStateException.class,
                () -> new PluginWebConfiguration(
                        List.of(new AlphaPlugin(), new AlphaPlugin())));
    }

    @Test
    void rejectsUnmanagedPluginControllers() {
        reject(PluginMvc.class, Unmanaged.class);
    }

    @Test
    void rejectsControllersWithoutAnInstalledOwner() {
        reject(Web.class, PluginWebConfiguration.class, Consumer.class);
    }

    @Test
    void rejectsQualifiedPathsInPluginControllers() {
        reject(PluginMvc.class, Foreign.class);
    }

    private static void awaitOpen(PluginServlet servlet, String prefix) throws Exception {
        while (request(servlet, prefix).getStatus() == 503) {
            Thread.sleep(10);
        }
    }

    private void start(PluginServlet servlet) {
        servlet.start(pluginEnvironment(), plugin -> Map.of());
    }

    private static MockHttpServletResponse request(PluginServlet servlet, String prefix)
            throws Exception {
        return request(servlet, prefix, "records");
    }

    private static MockHttpServletResponse request(
            PluginServlet servlet,
            String prefix,
            String path) throws Exception {
        var request = new MockHttpServletRequest(
                servlet.getServletContext(),
                "GET",
                prefix + "/" + path);
        request.setServletPath(prefix);
        request.setPathInfo("/" + path);
        request.setHttpServletMapping(new MockHttpServletMapping(
                path,
                prefix + "/*",
                servlet.getServletName(),
                MappingMatch.PATH));
        var response = new MockHttpServletResponse();
        servlet.service(request, response);
        return response;
    }

    private static GenericWebApplicationContext context(PluginServlet servlet) {
        String name = FrameworkServlet.SERVLET_CONTEXT_PREFIX + servlet.getServletName();
        return (GenericWebApplicationContext) servlet.application().getAttribute(name);
    }

    private static void reject(Class<?>... components) {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(components);
            var failure = assertThrows(RuntimeException.class, context::refresh);
            var cause = NestedExceptionUtils.getMostSpecificCause(failure);
            assertTrue(cause.getMessage().contains("plugin"), cause.getMessage());
        }
    }
}
