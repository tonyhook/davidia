package cc.tonyhook.davidia;

import java.lang.reflect.Method;

import cc.tonyhook.davidia.core.plugin.BusinessRestController;
import cc.tonyhook.davidia.core.plugin.ClientRestController;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.web.servlet.config.annotation.DelegatingWebMvcConfiguration;
import org.springframework.web.servlet.mvc.condition.RequestCondition;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class PluginMvc extends DelegatingWebMvcConfiguration {
    @Override
    protected RequestMappingHandlerMapping createRequestMappingHandlerMapping() {
        return new RequestMappingHandlerMapping() {
            @Override
            protected RequestMappingInfo getMappingForMethod(Method method, Class<?> type) {
                var mapping = super.getMappingForMethod(method, type);
                if (mapping == null) {
                    return null;
                }
                boolean client = isClient(type);
                if (client == isBusiness(type) || mapping.getPatternValues()
                        .stream()
                        .anyMatch(PluginMvc::invalidPath)) {
                    throw new IllegalStateException("Invalid plugin mapping on " + method);
                }
                return mapping.addCustomCondition(new Api(client));
            }
        };
    }

    static boolean hasApiAnnotation(Class<?> type) {
        return isBusiness(type) || isClient(type);
    }

    static boolean reserved(String path) {
        return path.equals("/api/client") || path.startsWith("/api/client/")
                || path.equals("/api/biz") || path.startsWith("/api/biz/");
    }

    private static boolean invalidPath(String path) {
        return path.startsWith("/api/") || path.contains("/../") || path.endsWith("/..");
    }

    private static boolean isBusiness(Class<?> type) {
        return AnnotatedElementUtils.hasAnnotation(type, BusinessRestController.class);
    }

    private static boolean isClient(Class<?> type) {
        return AnnotatedElementUtils.hasAnnotation(type, ClientRestController.class);
    }

    // A private Spring Security exception cannot be caught by the host's filter.
    @RestControllerAdvice
    static class MethodSecurityErrors {
        @ExceptionHandler(AccessDeniedException.class)
        @ResponseStatus(HttpStatus.FORBIDDEN)
        void denied() {
        }
    }

    // Both servlet mappings strip their prefix before MVC matches the relative path.
    private record Api(boolean client) implements RequestCondition<Api> {
        @Override
        public Api combine(Api other) {
            return other;
        }

        @Override
        public Api getMatchingCondition(HttpServletRequest request) {
            return request.getServletPath().startsWith(client ? "/api/client/" : "/api/biz/")
                    ? this
                    : null;
        }

        @Override
        public int compareTo(Api other, HttpServletRequest request) {
            return 0;
        }
    }
}
