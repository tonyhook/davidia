package com.addavidia.platform.core.plugin;

import java.util.List;
import java.util.Map;

import com.addavidia.platform.core.auth.RequireTenantRole;
import com.addavidia.platform.core.auth.TenantAccess;
import com.addavidia.platform.core.auth.TenantScope;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class TenantWebConfiguration
        implements
            WebMvcConfigurer,
            HandlerInterceptor,
            HandlerMethodArgumentResolver {
    private static final String SCOPE = TenantScope.class.getName();

    private final PluginRegistry plugins;
    private final TenantAccess access;

    TenantWebConfiguration(PluginRegistry plugins, TenantAccess access) {
        this.plugins = plugins;
        this.access = access;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(this);
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        var role = requiredRole(method);
        if (role == null && !AnnotatedElementUtils.hasAnnotation(method.getBeanType(),
                TenantRestController.class)) {
            return true;
        }

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        var session = request.getSession(false);
        long tenantId = tenantId(request);
        var permission = method.getMethodAnnotation(RequirePermission.class);
        if (role != null) {
            access.requireRole(authentication, session, tenantId, role.value());
        } else if (permission != null) {
            access.requirePermission(authentication, session, tenantId, permission.value());
        } else if (method.hasMethodAnnotation(MemberOnly.class)) {
            String slug = plugins.pluginSlug(method.getBeanType());
            access.requireMember(authentication, session, tenantId, slug);
        } else {
            throw new IllegalStateException("Missing tenant authorization on " + method);
        }
        request.setAttribute(SCOPE, TenantScope.from(authentication, tenantId));
        return true;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == TenantScope.class;
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer container,
            NativeWebRequest request,
            WebDataBinderFactory binder) {
        if (request.getAttribute(SCOPE,
                RequestAttributes.SCOPE_REQUEST) instanceof TenantScope scope) {
            return scope;
        }
        throw new IllegalStateException("Missing verified tenant scope");
    }

    static RequireTenantRole requiredRole(HandlerMethod method) {
        if (!PluginRegistry.isCoreClass(method.getBeanType())) {
            return null;
        }
        var role = method.getMethodAnnotation(RequireTenantRole.class);
        return role != null
                ? role
                : AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(),
                        RequireTenantRole.class);
    }

    private long tenantId(HttpServletRequest request) {
        var variables = (Map<?, ?>) request
                .getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        try {
            return Long.parseLong((String) variables.get("tenantId"));
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }
}
