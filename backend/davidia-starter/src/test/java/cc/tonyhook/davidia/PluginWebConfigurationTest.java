package cc.tonyhook.davidia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cc.tonyhook.davidia.alpha.AlphaPlugin;
import cc.tonyhook.davidia.beta.BetaPlugin;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class PluginWebConfigurationTest {
    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class Web {
    }

    @Test
    void mountsIdenticalRelativePathsUnderTheirOwners() throws Exception {
        try (var context = application(AlphaPlugin.class,
                AlphaPlugin.Records.class,
                AlphaPlugin.Consumer.class,
                BetaPlugin.class,
                BetaPlugin.Records.class)) {
            context.refresh();
            var mappings = context.getBean(RequestMappingHandlerMapping.class);

            assertEquals(AlphaPlugin.Records.class,
                    controller(mappings, "/api/biz/alpha/records"));
            assertEquals(AlphaPlugin.Consumer.class,
                    controller(mappings, "/api/client/alpha/records"));
            assertEquals(BetaPlugin.Records.class,
                    controller(mappings, "/api/biz/beta/records"));
            assertNull(mappings.getHandler(new MockHttpServletRequest("GET", "/records")));
        }
    }

    @Test
    void rejectsUnmanagedPluginControllers() {
        reject(AlphaPlugin.class, AlphaPlugin.Unmanaged.class);
    }

    @Test
    void rejectsControllersWithoutAnInstalledOwner() {
        reject(AlphaPlugin.Records.class);
    }

    @Test
    void rejectsQualifiedPathsInPluginControllers() {
        reject(AlphaPlugin.class, AlphaPlugin.Foreign.class);
    }

    private static AnnotationConfigWebApplicationContext application(Class<?>... components) {
        var context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Web.class, PluginWebConfiguration.class);
        context.register(components);
        return context;
    }

    private static Class<?> controller(RequestMappingHandlerMapping mappings, String path)
            throws Exception {
        var chain = mappings.getHandler(new MockHttpServletRequest("GET", path));
        return ((HandlerMethod) chain.getHandler()).getBeanType();
    }

    private static void reject(Class<?>... components) {
        try (var context = application(components)) {
            var failure = assertThrows(IllegalStateException.class, context::refresh);
            assertTrue(failure.getMessage().contains("plugin"), failure.getMessage());
        }
    }
}
