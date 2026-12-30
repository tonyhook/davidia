package cc.tonyhook.davidia;

import java.util.Map;

import cc.tonyhook.davidia.core.plugin.ClientAccess;
import cc.tonyhook.davidia.core.plugin.ManagedWechatService;
import cc.tonyhook.davidia.core.plugin.PluginAccess;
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
            PluginAccess workspace,
            ClientAccess clients,
            ManagedWechatService wechat) {
        return plugin -> Map.of(
                PluginAccess.class.getName(),
                workspace,
                ClientAccess.class.getName(),
                clients,
                ManagedWechatService.class.getName(),
                wechat);
    }
}
