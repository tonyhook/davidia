package com.addavidia.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class AdminWebConfigurationTest {
    @Test
    void acceptsPageNavigationWithoutKnowingTheAngularRoute() {
        for (HttpMethod method : List.of(HttpMethod.GET, HttpMethod.HEAD)) {
            for (String path : List.of("/settings/profile", "/media/icon", "/assets/font")) {
                var view = resolve(method, path, "text/html,application/xhtml+xml,*/*;q=0.8");
                assertEquals("forward:/index.html", view.getViewName(), path);
            }
        }
    }

    @Test
    void leavesMissingApisAndAssetsToSpring() {
        for (String path : List.of(
                "/api",
                "/api/missing",
                "/missing.js",
                "/missing.css",
                "/images/missing.png",
                "/media/icon.png",
                "/assets/logo.svg",
                "/index.html")) {
            assertNull(resolve(HttpMethod.GET, path, MediaType.TEXT_HTML_VALUE), path);
        }
    }

    @Test
    void requiresAnExplicitHtmlRead() {
        for (String accept : List.of(
                MediaType.ALL_VALUE,
                MediaType.APPLICATION_JSON_VALUE,
                "text/html;q=0,*/*",
                "invalid")) {
            assertNull(resolve(HttpMethod.GET, "/settings", accept));
        }
        assertNull(resolve(HttpMethod.POST, "/settings", MediaType.TEXT_HTML_VALUE));
    }

    private ModelAndView resolve(HttpMethod method, String path, String accept) {
        var request = new MockHttpServletRequest(method.name(), path);
        request.setServletPath(path);
        request.addHeader(HttpHeaders.ACCEPT, accept);
        var resolvers = new ArrayList<HandlerExceptionResolver>();
        new AdminWebConfiguration().extendHandlerExceptionResolvers(resolvers);
        var missing = new NoResourceFoundException(method, path, "missing");
        return resolvers.getFirst()
                .resolveException(request, new MockHttpServletResponse(), null, missing);
    }
}
