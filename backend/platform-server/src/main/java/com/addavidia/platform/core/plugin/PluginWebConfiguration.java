package com.addavidia.platform.core.plugin;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Configuration(proxyBeanMethods = false)
class PluginWebConfiguration implements WebMvcConfigurer {
    private static final String APPS = "/api/apps/plugins";
    private static final String PLUGINS = "/api/plugins";

    private final PluginRegistry plugins;

    PluginWebConfiguration(PluginRegistry plugins) {
        this.plugins = plugins;
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        for (String slug : plugins.installed().keySet()) {
            configurer.addPathPrefix(APPS + "/" + slug,
                    type -> plugins.owns(slug, type)
                            && type.isAnnotationPresent(AppRestController.class));
            configurer.addPathPrefix(PLUGINS + "/" + slug + "/tenants/{tenantId}",
                    type -> plugins.owns(slug, type));
        }
    }

    @Bean
    SmartInitializingSingleton validatePluginMappings(
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings) {
        return () -> mappings.getHandlerMethods().forEach((mapping, handler) -> {
            var type = handler.getBeanType();
            if (!PluginRegistry.isPlatformClass(type)) {
                return;
            }

            if (PluginRegistry.isCoreClass(type)) {
                if (mapping.getPatternValues()
                        .stream()
                        .anyMatch(path -> path.equals(APPS) || path.startsWith(APPS + "/")
                                || path.equals(PLUGINS)
                                || path.startsWith(PLUGINS + "/"))) {
                    throw new IllegalStateException("Reserved plugin API path: " + mapping);
                }
                for (String path : mapping.getPatternValues()) {
                    validateTenantRoute(path, handler);
                }
                return;
            }

            String slug = plugins.pluginSlug(type);
            if (type.isAnnotationPresent(AppRestController.class)) {
                if (type.isAnnotationPresent(TenantRestController.class)
                        || !handler.hasMethodAnnotation(AppEndpoint.class)
                        || handler.hasMethodAnnotation(MemberOnly.class)
                        || handler.hasMethodAnnotation(RequirePermission.class)) {
                    throw new IllegalStateException("Invalid application endpoint: " + handler);
                }
                return;
            }

            if (handler.hasMethodAnnotation(AppEndpoint.class)
                    || !AnnotatedElementUtils.hasAnnotation(type, TenantRestController.class)) {
                throw new IllegalStateException(
                        "Expected @TenantRestController on " + type.getName());
            }

            var permission = handler.getMethodAnnotation(RequirePermission.class);
            if (handler.hasMethodAnnotation(MemberOnly.class) == (permission != null)) {
                throw new IllegalStateException(
                        "Declare exactly one of @MemberOnly or @RequirePermission on "
                                + handler);
            }
            if (permission != null && plugins.permissionOwner(permission.value())
                    .filter(slug::equals)
                    .isEmpty()) {
                throw new IllegalStateException(
                        "Unknown permission for " + slug + ": " + permission.value() + " on "
                                + handler);
            }
        });
    }

    private static void validateTenantRoute(String path, HandlerMethod handler) {
        boolean requiresRole = TenantWebConfiguration.requiredRole(handler) != null;
        if (path.startsWith("/api/tenants/{tenantId}/") != requiresRole) {
            throw new IllegalStateException("Invalid @RequireTenantRole mapping: " + handler);
        }
        if (path.startsWith("/api/tenants/") && !requiresRole
                && !handler.hasMethodAnnotation(PreAuthorize.class) && !AnnotatedElementUtils
                        .hasAnnotation(handler.getBeanType(), PreAuthorize.class)) {
            throw new IllegalStateException("Missing tenant authorization on " + handler);
        }
    }
}
