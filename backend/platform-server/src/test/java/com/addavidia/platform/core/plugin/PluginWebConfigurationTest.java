package com.addavidia.platform.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.addavidia.platform.charts.ChartPlugin;
import com.addavidia.platform.core.auth.RequireTenantRole;
import com.addavidia.platform.core.auth.TenantPlatformRole;
import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.auth.TenantWebFixtures;
import com.addavidia.platform.sample.SamplePlugin;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class PluginWebConfigurationTest {
    @EnableWebMvc
    static class Web {
    }

    @RestController
    static class CoreRoutes {
        @GetMapping("/api/me")
        String profile() {
            return "core";
        }
    }

    @RestController
    static class ReservedRoute {
        @GetMapping("/api/plugins/other/records")
        String records() {
            return "core";
        }
    }

    @Test
    void prefixesTenantRoutesAndPreservesCoreRoutes() {
        var plugin = new SamplePlugin("test-charts");
        assertEquals(
                Set.of("/api/me",
                        "/api/plugins/test-charts/tenants/{tenantId}/records/{id}",
                        "/api/plugins/test-charts/tenants/{tenantId}/avatar"),
                routes(List.of(plugin),
                        CoreRoutes.class,
                        SamplePlugin.TenantRoutes.class,
                        SamplePlugin.MemberRoutes.class));
    }

    @Test
    void rejectsUnscopedControllersAndInvalidPolicies() {
        var plugins = List.<BusinessPlugin>of(new SamplePlugin("test-charts"));
        var invalid = List.of(SamplePlugin.Routes.class,
                SamplePlugin.MissingAppPolicy.class,
                SamplePlugin.Missing.class,
                SamplePlugin.Conflicting.class,
                SamplePlugin.Unknown.class);

        for (var controller : invalid) {
            assertThrows(IllegalStateException.class, () -> routes(plugins, controller));
        }
    }

    @Test
    void rejectsPermissionsRegisteredByAnotherPlugin() {
        var plugins = List.<BusinessPlugin>of(new SamplePlugin("sample"), new ChartPlugin());
        var failure = assertThrows(IllegalStateException.class,
                () -> routes(plugins, SamplePlugin.TenantRoutes.class));
        assertTrue(failure.getMessage()
                .contains("Unknown permission for sample: test-charts:record:read"));
    }

    @RestController
    @RequireTenantRole(TenantPlatformRole.TENANT_ADMIN)
    static class TenantAdminRoutes {
        @GetMapping("/api/tenants/{tenantId}/members")
        String members(TenantScope scope) {
            return String.valueOf(scope.tenantId());
        }
    }

    @RestController
    static class MissingTenantRole {
        @GetMapping("/api/tenants/{tenantId}/members")
        String members() {
            return "unprotected";
        }
    }

    @Test
    void tenantAdministrationRequiresAnExplicitRole() {
        assertThrows(IllegalStateException.class,
                () -> routes(List.of(), MissingTenantRole.class));
    }

    @Test
    void checksTheActiveTenantAndItsRoleWithoutAPlugin() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            configure(context, List.of());
            context.register(TenantWebConfiguration.class,
                    TenantWebFixtures.class,
                    TenantAdminRoutes.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context).build();
            var session = TenantWebFixtures.memberSession();
            var result = mvc.perform(get("/api/tenants/10/members").session(session))
                    .andReturn();
            assertEquals("10", result.getResponse().getContentAsString());
            var stale = assertThrows(ServletException.class,
                    () -> mvc.perform(get("/api/tenants/30/members").session(session)));
            assertTrue(stale.getCause() instanceof AccessDeniedException);
            var member = TenantWebFixtures.memberSession(20);
            var denied = assertThrows(ServletException.class,
                    () -> mvc.perform(get("/api/tenants/20/members").session(member)));
            assertTrue(denied.getCause() instanceof AccessDeniedException);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void authorizesHandlersWithoutScopeParameters() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            configure(context, List.of(new SamplePlugin("test-charts")));
            context.register(TenantWebConfiguration.class,
                    TenantWebFixtures.class,
                    SamplePlugin.MemberRoutes.class,
                    SamplePlugin.TenantRoutes.class);
            context.refresh();

            var mvc = MockMvcBuilders.webAppContextSetup(context).build();
            var session = TenantWebFixtures.memberSession();
            String base = "/api/plugins/test-charts/tenants/";
            var avatar = mvc.perform(get(base + "10/avatar").session(session)).andReturn();
            assertEquals("avatar", avatar.getResponse().getContentAsString());

            var denied = List.of("10/records/1", "20/avatar");
            for (String path : denied) {
                var failure = assertThrows(ServletException.class,
                        () -> mvc.perform(get(base + path).session(session)));
                assertTrue(failure.getCause() instanceof AccessDeniedException);
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void reservesThePluginNamespaceEvenWithoutPlugins() {
        assertEquals(Set.of("/api/me"), routes(List.of(), CoreRoutes.class));
        assertThrows(IllegalStateException.class, () -> routes(List.of(), ReservedRoute.class));
        assertThrows(IllegalStateException.class,
                () -> routes(List.of(), SamplePlugin.Routes.class));
    }

    private Set<String> routes(List<BusinessPlugin> plugins, Class<?>... controllers) {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            configure(context, plugins);
            context.register(controllers);
            context.refresh();

            return context.getBean(RequestMappingHandlerMapping.class)
                    .getHandlerMethods()
                    .keySet()
                    .stream()
                    .flatMap(mapping -> mapping.getPatternValues().stream())
                    .collect(Collectors.toSet());
        }
    }

    private void configure(
            AnnotationConfigWebApplicationContext context,
            List<BusinessPlugin> plugins) {
        context.setServletContext(new MockServletContext());
        context.addBeanFactoryPostProcessor(
                factory -> factory.registerSingleton("plugins", new PluginRegistry(plugins)));
        context.register(Web.class, PluginWebConfiguration.class);
    }
}
