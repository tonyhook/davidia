package com.addavidia.platform;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Configuration(proxyBeanMethods = false)
class AdminWebConfiguration implements WebMvcConfigurer {
    @Override
    public void extendHandlerExceptionResolvers(List<HandlerExceptionResolver> resolvers) {
        resolvers.addFirst((request, response, handler, error) -> {
            if (!(error instanceof NoResourceFoundException) || !isPageRequest(request)) {
                return null;
            }
            response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT);
            return new ModelAndView("forward:/index.html");
        });
    }

    private static boolean isPageRequest(HttpServletRequest request) {
        String method = request.getMethod();
        if (!HttpMethod.GET.matches(method) && !HttpMethod.HEAD.matches(method)) {
            return false;
        }
        String path = request.getServletPath();
        if (path.equals("/api") || path.startsWith("/api/")
                || MediaTypeFactory.getMediaType(path).isPresent()) {
            return false;
        }
        try {
            return MediaType.parseMediaTypes(request.getHeader(HttpHeaders.ACCEPT)).stream()
                    .anyMatch(
                            type -> type.getQualityValue() > 0
                                    && MediaType.TEXT_HTML.includes(type));
        } catch (InvalidMediaTypeException ignored) {
            return false;
        }
    }
}
