package cc.tonyhook.davidia;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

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
}
