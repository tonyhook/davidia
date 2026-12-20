package com.addavidia.platform.core.auth;

import org.springframework.security.core.Authentication;

public record TenantScope(long bizId, long tenantId) {
    public static TenantScope from(Authentication authentication, long tenantId) {
        var principal = (AccountPrincipal) authentication.getPrincipal();
        return new TenantScope(principal.bizId(), tenantId);
    }
}
