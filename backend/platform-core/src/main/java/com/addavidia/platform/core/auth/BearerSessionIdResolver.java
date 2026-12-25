package com.addavidia.platform.core.auth;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.session.web.http.HttpSessionIdResolver;

final class BearerSessionIdResolver implements HttpSessionIdResolver {
    private static final String BEARER_PREFIX = "Bearer ";

    @Override
    public List<String> resolveSessionIds(HttpServletRequest request) {
        if (request.getRequestURI().startsWith(request.getContextPath() + "/api/apps/")) {
            return List.of();
        }

        String value = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (value == null
                || !value.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())
                || value.length() <= BEARER_PREFIX.length()) {
            return List.of();
        }

        return List.of(value.substring(BEARER_PREFIX.length()));
    }

    @Override
    public void setSessionId(
            HttpServletRequest request,
            HttpServletResponse response,
            String id) {
        response.setHeader(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + id);
    }

    @Override
    public void expireSession(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.AUTHORIZATION, "");
    }
}
