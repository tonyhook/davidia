package com.addavidia.platform.core.auth;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.session.web.http.HttpSessionIdResolver;

@Configuration(proxyBeanMethods = false)
class ApiSecurity {
    private static final String LOGIN_PATH = "/api/login";
    private static final String BEARER_PREFIX = "Bearer ";

    @Bean
    PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    HttpSessionIdResolver bearerSessions() {
        return new HttpSessionIdResolver() {
            @Override
            public List<String> resolveSessionIds(HttpServletRequest request) {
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
        };
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http
                // Sessions are accepted only from an explicit Authorization header.
                .csrf(csrf -> csrf.disable()).requestCache(cache -> cache.disable())
                .authorizeHttpRequests(
                        routes -> routes.requestMatchers("/api", "/api/**").authenticated()
                                .requestMatchers(HttpMethod.GET, "/**").permitAll()
                                .requestMatchers(HttpMethod.HEAD, "/**").permitAll().anyRequest()
                                .authenticated())
                .exceptionHandling(
                        errors -> errors.authenticationEntryPoint(
                                (request, response, ex) -> response
                                        .setStatus(HttpServletResponse.SC_UNAUTHORIZED)))
                .formLogin(
                        login -> login.loginPage(LOGIN_PATH).loginProcessingUrl(LOGIN_PATH)
                                .successHandler(
                                        (request, response, auth) -> response
                                                .setStatus(HttpServletResponse.SC_NO_CONTENT))
                                .failureHandler(
                                        (request, response, ex) -> response
                                                .setStatus(HttpServletResponse.SC_UNAUTHORIZED))
                                .permitAll())
                .logout(
                        logout -> logout
                                .logoutRequestMatcher(
                                        request -> HttpMethod.POST.matches(request.getMethod())
                                                && "/api/logout".equals(request.getServletPath()))
                                .logoutSuccessHandler(
                                        (request, response, auth) -> response
                                                .setStatus(HttpServletResponse.SC_NO_CONTENT)))
                .build();
    }
}
