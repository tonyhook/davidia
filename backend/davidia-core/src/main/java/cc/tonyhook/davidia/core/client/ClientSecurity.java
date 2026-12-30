package cc.tonyhook.davidia.core.client;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration(proxyBeanMethods = false)
class ClientSecurity {
    @Bean
    @Order(1)
    SecurityFilterChain clientApi(HttpSecurity http, ClientDeploymentAccess access)
            throws Exception {
        var route = PathPatternRequestMatcher.pathPattern("/api/client/{slug}/**");
        return http.securityMatcher("/api/client/**")
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .csrf(csrf -> csrf.disable())
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(routes -> routes.requestMatchers(route)
                        .access((authentication, context) -> new AuthorizationDecision(
                                access.admit(context.getRequest(),
                                        context.getVariables().get("slug"))))
                        .anyRequest()
                        .denyAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) -> response
                                .setStatus(HttpServletResponse.SC_FORBIDDEN)))
                .build();
    }
}
