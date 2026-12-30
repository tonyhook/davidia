package cc.tonyhook.davidia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.ClientAccess;
import cc.tonyhook.davidia.core.plugin.ClientDeployment;
import cc.tonyhook.davidia.core.plugin.ClientPlatform;
import cc.tonyhook.davidia.core.plugin.ManagedWechatService;
import cc.tonyhook.davidia.core.plugin.PluginAccess;
import jakarta.servlet.http.MappingMatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletMapping;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import org.springframework.mock.web.MockServletContext;

class PluginAssemblyIT {
    @TempDir
    Path config;

    @Test
    void twoHostsCanLoadAndCloseTheSameBundleIndependently() throws Exception {
        var caller = Thread.currentThread().getContextClassLoader();
        Path directory;
        try (var first = host(); var second = host()) {
            var a = first.getBean(BusinessPlugin.class);
            var b = second.getBean(BusinessPlugin.class);
            var loader = a.getClass().getClassLoader();
            directory = Path.of(
                    a.getClass().getProtectionDomain().getCodeSource().getLocation().toURI())
                    .getParent();
            assertTrue(Files.isDirectory(directory));
            assertNotSame(loader, b.getClass().getClassLoader());
            var spring = loader.loadClass(AnnotationConfigApplicationContext.class.getName());
            boolean shared = "provided".equals(System.getProperty("davidia.framework.scope"));
            assertEquals(shared, spring == AnnotationConfigApplicationContext.class);
            assertSame(BusinessPlugin.class, loader.loadClass(BusinessPlugin.class.getName()));
            assertThrows(ClassNotFoundException.class,
                    () -> caller.loadClass(a.getClass().getName()));
            for (String name : List.of(
                    "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
                    "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
                    "cc.tonyhook.davidia.PlatformAutoConfiguration")) {
                assertThrows(ClassNotFoundException.class, () -> loader.loadClass(name));
            }
            var healthy = start(a);
            try {
                Files.writeString(config.resolve("example.yml"), "invalid: [");
                var failed = start(b);
                try {
                    assertEquals(503, request(failed, "client").getStatus());
                    assertEquals(404, request(healthy, "biz").getStatus());
                    var response = request(healthy, "client");
                    assertEquals(200, response.getStatus());
                    assertEquals("{\"client\":\"miniapp\"}", response.getContentAsString());
                } finally {
                    failed.destroy();
                }
            } finally {
                healthy.destroy();
            }
            assertSame(caller, Thread.currentThread().getContextClassLoader());
        }
        assertFalse(Files.exists(directory));
    }

    private AnnotationConfigApplicationContext host() {
        var host = new AnnotationConfigApplicationContext();
        host.addBeanFactoryPostProcessor(PlatformAutoConfiguration.installPlugins());
        host.refresh();
        return host;
    }

    private PluginServlet start(BusinessPlugin plugin) throws Exception {
        var servlet = new PluginServlet(plugin);
        servlet.init(new MockServletConfig(new MockServletContext(), "plugin-example"));
        servlet.start(
                new MockEnvironment().withProperty("davidia.plugin-config-directory",
                        config.toString()),
                owner -> {
                    var beans = new HashMap<String, Object>();
                    for (var type : List.of(ClientAccess.class,
                            PluginAccess.class,
                            ManagedWechatService.class)) {
                        beans.put(type.getName(),
                                Proxy.newProxyInstance(type.getClassLoader(),
                                        new Class<?>[]{type},
                                        this::invoke));
                    }
                    return beans;
                });
        return servlet;
    }

    private Object invoke(Object proxy, Method method, Object[] arguments) {
        if (method.getName().equals("requireClientDeployment")) {
            return new ClientDeployment(1, 1, "miniapp", ClientPlatform.WECHAT_MINI_PROGRAM);
        }
        throw new AssertionError(method);
    }

    private MockHttpServletResponse request(PluginServlet servlet, String kind)
            throws Exception {
        String prefix = "/api/" + kind + "/example";
        var request = new MockHttpServletRequest(
                servlet.getServletContext(),
                "GET",
                prefix + "/home");
        request.setServletPath(prefix);
        request.setPathInfo("/home");
        request.setHttpServletMapping(new MockHttpServletMapping(
                "home",
                prefix + "/*",
                servlet.getServletName(),
                MappingMatch.PATH));
        var response = new MockHttpServletResponse();
        servlet.service(request, response);
        return response;
    }
}
