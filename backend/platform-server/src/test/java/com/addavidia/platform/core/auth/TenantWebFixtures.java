package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.plugin.PluginRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

public class TenantWebFixtures {
    @Bean
    TenantAccess access(PluginRegistry plugins) {
        var permissions = new TenantPermissionRepository(null) {
            @Override
            boolean hasMembership(AccountPrincipal principal, long tenantId, String slug) {
                return tenantId == 10 && slug.equals("test-charts");
            }

            @Override
            boolean hasPermission(
                    AccountPrincipal principal,
                    long tenantId,
                    String slug,
                    String permission) {
                return false;
            }
        };
        return new TenantAccess(plugins, permissions);
    }

    public static MockHttpSession memberSession() {
        var principal = new AccountPrincipal(1, 1L, 0);
        var auth = UsernamePasswordAuthenticationToken
                .authenticated(principal, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
        var session = new MockHttpSession();
        session.setAttribute(TenantAccess.ACTIVE_TENANT, 10L);
        return session;
    }
}
