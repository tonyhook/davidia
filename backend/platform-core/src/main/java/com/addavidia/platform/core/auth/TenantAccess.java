package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.plugin.PluginRegistry;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public class TenantAccess {
    static final String ACTIVE_TENANT = TenantAccess.class.getName() + ".tenantId";

    private final PluginRegistry plugins;
    private final TenantPermissionRepository permissions;

    TenantAccess(PluginRegistry plugins, TenantPermissionRepository permissions) {
        this.plugins = plugins;
        this.permissions = permissions;
    }

    public void requirePermission(
            Authentication authentication,
            HttpSession session,
            long tenantId,
            String permission) {
        if (!Long.valueOf(tenantId).equals(session.getAttribute(ACTIVE_TENANT))
                || !allows(authentication, tenantId, permission)) {
            throw new AccessDeniedException("Tenant permission required");
        }
    }

    List<String> permissions(AccountPrincipal principal, long tenantId) {
        return permissions.findPermissions(principal, tenantId)
                .stream()
                .filter(key -> plugins.permissionOwner(key).isPresent())
                .toList();
    }

    boolean allows(Authentication authentication, long tenantId, String permission) {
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
