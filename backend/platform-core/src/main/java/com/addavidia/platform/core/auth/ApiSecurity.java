package com.addavidia.platform.core.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.session.web.http.HttpSessionIdResolver;

@EnableMethodSecurity
@Configuration(proxyBeanMethods = false)
class ApiSecurity {
    private static final String LOGIN_PATH = "/api/login";

    @Bean
    @Order(1)
    SecurityFilterChain applications(HttpSecurity http) throws Exception {
        return http.securityMatcher("/api/apps/plugins/**")
                .csrf(csrf -> csrf.disable())
                .requestCache(cache -> cache.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(routes -> routes.anyRequest().permitAll())
                .build();
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, EntryAccess access) throws Exception {
        var api = PathPatternRequestMatcher.pathPattern("/api/**");
        return http
                // Sessions are accepted only from an explicit Authorization header.
                .csrf(csrf -> csrf.disable())
                .requestCache(cache -> cache.disable())
                .addFilterBefore(new EntryRoleFilter(api, access), AuthorizationFilter.class)
                .authorizeHttpRequests(routes -> routes.requestMatchers(api)
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/**")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) -> response
                                .setStatus(HttpServletResponse.SC_UNAUTHORIZED)))
                .formLogin(login -> login.loginPage(LOGIN_PATH)
                        .loginProcessingUrl(LOGIN_PATH)
                        .successHandler((request, response, auth) -> response
                                .setStatus(HttpServletResponse.SC_NO_CONTENT))
                        .failureHandler((request, response, ex) -> response
                                .setStatus(HttpServletResponse.SC_UNAUTHORIZED))
                        .permitAll())
                .logout(logout -> logout
                        .logoutRequestMatcher(
                                request -> HttpMethod.POST.matches(request.getMethod())
                                        && "/api/logout".equals(request.getServletPath()))
                        .logoutSuccessHandler((request, response, auth) -> response
                                .setStatus(HttpServletResponse.SC_NO_CONTENT)))
                .build();
    }

    @Bean
    AccountAuthenticationProvider authenticationProvider(
            EntryAccess access,
            HttpServletRequest request,
            PasswordEncoder encoder) {
        return new AccountAuthenticationProvider(access, request, encoder);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    HttpSessionIdResolver bearerSessions() {
        return new BearerSessionIdResolver();
    }
}
