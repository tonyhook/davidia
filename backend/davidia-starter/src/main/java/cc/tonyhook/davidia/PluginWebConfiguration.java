package cc.tonyhook.davidia;

import java.util.List;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Configuration(proxyBeanMethods = false)
class PluginWebConfiguration {
    private final List<PluginServlet> servlets;

    PluginWebConfiguration(List<BusinessPlugin> plugins) {
        servlets = plugins.stream()
                .map(PluginServlet::new)
                .toList();
        for (var plugin : plugins) {
            if (servlets.stream().filter(s -> s.owns(plugin.getClass())).count() != 1) {
                throw new IllegalStateException(
                        "Overlapping plugin packages: " + plugin.getClass().getPackageName());
            }
        }
    }

    @Bean
    ServletContextInitializer mountPlugins() {
        return context -> {
            for (var servlet : servlets) {
                servlet.mount(context);
            }
        };
    }

    @Bean
    SmartInitializingSingleton validatePlatformMappings(
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings) {
        return () -> mappings.getHandlerMethods().forEach((mapping, handler) -> {
            var type = handler.getBeanType();
            if (PluginMvc.hasApiAnnotation(type)
                    || servlets.stream().anyMatch(s -> s.owns(type))
                    || mapping.getPatternValues().stream().anyMatch(PluginMvc::reserved)) {
                throw new IllegalStateException(
                        "Unexpected plugin mapping in platform: " + handler);
            }
        });
    }

    List<PluginServlet> servlets() {
        return servlets;
    }
}
