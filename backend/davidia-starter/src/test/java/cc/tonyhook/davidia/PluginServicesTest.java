package cc.tonyhook.davidia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import cc.tonyhook.davidia.alpha.AlphaPlugin;
import cc.tonyhook.davidia.beta.BetaPlugin;
import cc.tonyhook.davidia.core.client.ClientDeploymentAccess;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.ClientAccess;
import cc.tonyhook.davidia.core.plugin.PluginAccess;
import cc.tonyhook.davidia.core.plugin.PluginCapability;
import cc.tonyhook.davidia.core.tenant.WorkspaceAccess;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

class PluginServicesTest {
    @Test
    void providesCoreServicesWithNoOptionalCapabilities() {
        try (var host = new AnnotationConfigApplicationContext(Services.class)) {
            var beans = bind(host, new AlphaPlugin());
            assertNotNull(beans.getBean(PluginAccess.class));
            assertNotNull(beans.getBean(ClientAccess.class));
            assertTrue(beans.getBeansOfType(Name.class).isEmpty());
        }
    }

    @Test
    void bindsEachAdditionalCapabilityToItsOwnPlugin() {
        try (var host = new AnnotationConfigApplicationContext(
                Services.class,
                Names.class,
                Versions.class)) {
            var alpha = bind(host, new AlphaPlugin());
            var beta = bind(host, new BetaPlugin());
            assertEquals("Alpha", alpha.getBean(Name.class).value());
            assertEquals("Beta", beta.getBean(Name.class).value());
            assertEquals("1", beta.getBean(Version.class).value());
        }
    }

    private static DefaultListableBeanFactory bind(
            AnnotationConfigApplicationContext host,
            BusinessPlugin plugin) {
        var beans = new DefaultListableBeanFactory();
        host.getBean(PluginServices.class).bind(plugin).forEach(beans::registerSingleton);
        return beans;
    }

    @Configuration(proxyBeanMethods = false)
    static class Services {
        @Bean
        PluginServices services(
                @Lazy WorkspaceAccess workspace,
                @Lazy ClientDeploymentAccess clients,
                List<PluginCapability<?>> capabilities) {
            return new PlatformAutoConfiguration()
                    .pluginServices(workspace, clients, capabilities);
        }
    }

    record Name(String value) {
    }

    record Version(String value) {
    }

    static class Names implements PluginCapability<Name> {
        @Override
        public Class<Name> type() {
            return Name.class;
        }

        @Override
        public Name bind(BusinessPlugin plugin) {
            return new Name(plugin.descriptor().name());
        }
    }

    static class Versions implements PluginCapability<Version> {
        @Override
        public Class<Version> type() {
            return Version.class;
        }

        @Override
        public Version bind(BusinessPlugin plugin) {
            return new Version(plugin.descriptor().version());
        }
    }
}
