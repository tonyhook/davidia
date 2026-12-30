package cc.tonyhook.davidia;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import cc.tonyhook.davidia.core.client.ClientDeploymentAccess;
import cc.tonyhook.davidia.core.plugin.ClientAccess;
import cc.tonyhook.davidia.core.plugin.PluginAccess;
import cc.tonyhook.davidia.core.plugin.PluginCapability;
import cc.tonyhook.davidia.core.tenant.WorkspaceAccess;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

@AutoConfiguration
@ComponentScan("cc.tonyhook.davidia.core")
@Import({AdminWebConfiguration.class, PluginWebConfiguration.class, ApiExceptionHandler.class})
public class PlatformAutoConfiguration {
    @Bean
    static BeanFactoryPostProcessor installPlugins() {
        return beans -> {
            var factory = (DefaultListableBeanFactory) beans;
            var bundles = new PluginBundles();
            factory.registerDisposableBean(PluginBundles.class.getName(), bundles::close);
            bundles.install(factory);
        };
    }

    @Bean
    PluginRuntime pluginRuntime(
            PluginWebConfiguration web,
            Environment environment,
            PluginServices services) {
        return new PluginRuntime(web.servlets(), environment, services);
    }

    @Bean
    PluginServices pluginServices(
            WorkspaceAccess workspace,
            ClientDeploymentAccess clients,
            List<PluginCapability<?>> capabilities) {
        return plugin -> {
            var beans = new LinkedHashMap<String, Object>();
            beans.put(PluginAccess.class.getName(),
                    new PluginServices.Workspace(workspace, plugin));
            beans.put(ClientAccess.class.getName(),
                    new PluginServices.Clients(clients, plugin));

            for (var capability : capabilities) {
                var type = capability.type();
                if (beans.containsKey(type.getName())) {
                    throw new IllegalStateException(
                            "Duplicate plugin service " + type.getName());
                }
                beans.put(type.getName(), type.cast(capability.bind(plugin)));
            }
            return Map.copyOf(beans);
        };
    }
}
