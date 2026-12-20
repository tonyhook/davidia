package com.addavidia.platform.core.auth;

import com.addavidia.platform.core.plugin.PluginRegistry;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public class TenantAccess {
    private final PluginRegistry plugins;
    private final TenantPermissionRepository permissions;

    TenantAccess(PluginRegistry plugins, TenantPermissionRepository permissions) {
        this.plugins = plugins;
        this.permissions = permissions;
    }

    public boolean allows(Authentication authentication, long tenantId, String permission) {
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AccountPrincipal principal)
                || principal.bizId() == null) {
            return false;
        }

        return plugins.permissionOwner(permission)
                .map(slug -> permissions.hasPermission(principal, tenantId, slug, permission))
                .orElse(false);
    }
}
