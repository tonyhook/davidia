package com.addavidia.platform.core.plugin;

import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

import com.addavidia.platform.core.app.AppScope;
import com.addavidia.platform.core.app.AppSessions;
import com.addavidia.platform.core.app.WechatMiniProgramAccess;
import com.addavidia.platform.core.wechat.WechatService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class AppWebConfiguration
        implements
            WebMvcConfigurer,
            HandlerInterceptor,
            HandlerMethodArgumentResolver {
    private static final Pattern REFERER = Pattern.compile(
            "https://servicewechat[.]com/([a-zA-Z0-9_-]{1,64})/(?:[0-9]+|devtools)/page-frame[.]html");
    private static final Pattern BEARER = Pattern.compile("(?i:Bearer) ([a-zA-Z0-9_-]{43})");

    private final PluginRegistry plugins;
    private final WechatMiniProgramAccess miniPrograms;
    private final StringRedisTemplate redis;
    private final long ttl;

    AppWebConfiguration(
            PluginRegistry plugins,
            WechatMiniProgramAccess miniPrograms,
            StringRedisTemplate redis,
            @Value("${davidia.app-session-ttl:PT24H}") Duration lifetime) {
        this.plugins = plugins;
        this.miniPrograms = miniPrograms;
        this.redis = redis;
        ttl = lifetime.toSeconds();

        if (ttl < 1) {
            throw new IllegalArgumentException("Invalid application session lifetime");
        }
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
        if (!(handler instanceof HandlerMethod method)
                || !method.getBeanType().isAnnotationPresent(AppRestController.class)) {
            return true;
        }

        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        var refs = request.getHeaders(HttpHeaders.REFERER);
        var match = REFERER.matcher(refs.hasMoreElements() ? refs.nextElement() : "");
        if (!match.matches() || refs.hasMoreElements()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }

        String slug = plugins.pluginSlug(method.getBeanType());
        var entry = miniPrograms.resolve(match.group(1), slug);
        var route = entry.route();

        String token = token(request);
        var sessions = new AppSessions(redis, route, slug, token, ttl);
        var policy = method.getMethodAnnotation(AppEndpoint.class);
        if (sessions.current().isEmpty()
                && (token != null || policy == null || !policy.anonymous())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        request.setAttribute(AppScope.class.getName(), route.scope());
        request.setAttribute(AppSessions.class.getName(), sessions);
        request.setAttribute(WechatService.class.getName(), entry.wechat());
        return true;
    }

    private String token(HttpServletRequest request) {
        var headers = request.getHeaders(HttpHeaders.AUTHORIZATION);
        if (!headers.hasMoreElements()) {
            return null;
        }

        var bearer = BEARER.matcher(headers.nextElement());
        if (!bearer.matches() || headers.hasMoreElements()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        return bearer.group(1);
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        var type = parameter.getParameterType();
        return type == AppScope.class || type == AppSessions.class
                || type == WechatService.class;
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer container,
            NativeWebRequest request,
            WebDataBinderFactory binder) {
        var value = request.getAttribute(parameter.getParameterType().getName(),
                RequestAttributes.SCOPE_REQUEST);
        if (value == null) {
            throw new IllegalStateException("Missing application context");
        }

        return value;
    }
}
