package cc.tonyhook.davidia;

import java.util.List;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.BusinessRestController;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Configuration(proxyBeanMethods = false)
class PluginWebConfiguration implements WebMvcConfigurer {
    private static final String BUSINESS = "/api/biz";

    private final List<Namespace> namespaces;

    PluginWebConfiguration(List<BusinessPlugin> plugins) {
        namespaces = plugins.stream()
                .map(plugin -> new Namespace(
                        AopUtils.getTargetClass(plugin).getPackageName(),
                        BUSINESS + "/" + plugin.descriptor().slug()))
                .toList();
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        for (var namespace : namespaces) {
            configurer.addPathPrefix(namespace.prefix(),
                    type -> namespace.owns(type) && isBusinessController(type));
        }
    }

    @Bean
    SmartInitializingSingleton validatePluginMappings(
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings) {
        return () -> mappings.getHandlerMethods().forEach(this::validate);
    }

    private void validate(RequestMappingInfo mapping, HandlerMethod handler) {
        var type = handler.getBeanType();
        var owners = namespaces.stream().filter(namespace -> namespace.owns(type)).toList();
        boolean business = isBusinessController(type);
        var paths = mapping.getPatternValues();
        if (owners.isEmpty() && !business
                && paths.stream().noneMatch(PluginWebConfiguration::isBusinessPath)) {
            return;
        }

        if (owners.size() != 1 || !business) {
            throw new IllegalStateException(
                    "Expected one plugin owner and "
                            + "@BusinessRestController for " + handler);
        }

        var owner = owners.getFirst();
        for (var path : paths) {
            if (!owner.accepts(path)) {
                throw new IllegalStateException(
                        "Invalid plugin mapping " + path + " on " + handler);
            }
        }
    }

    private static boolean isBusinessController(Class<?> type) {
        return AnnotatedElementUtils.hasAnnotation(type, BusinessRestController.class);
    }

    private static boolean isBusinessPath(String path) {
        return path.equals(BUSINESS) || path.startsWith(BUSINESS + "/");
    }

    private record Namespace(String root, String prefix) {
        boolean owns(Class<?> type) {
            String name = type.getPackageName();
            return name.equals(root) || name.startsWith(root + ".");
        }

        boolean accepts(String path) {
            if (path.equals(prefix)) {
                return true;
            }
            if (!path.startsWith(prefix + "/")) {
                return false;
            }

            String relative = path.substring(prefix.length());
            return !relative.startsWith("/api/") && !relative.contains("/../")
                    && !relative.endsWith("/..");
        }
    }
}
