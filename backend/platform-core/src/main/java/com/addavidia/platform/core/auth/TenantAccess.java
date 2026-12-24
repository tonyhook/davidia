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

    public void requireRole(
            Authentication authentication,
            HttpSession session,
            long tenantId,
            TenantPlatformRole role) {
        var principal = activePrincipal(authentication, session, tenantId);
        if (!platformRoles(principal, tenantId).contains(role.name())) {
            throw new AccessDeniedException("Tenant role required");
        }
    }

    public void requireMember(
            Authentication authentication,
            HttpSession session,
            long tenantId,
            String slug) {
        var principal = activePrincipal(authentication, session, tenantId);
        if (!permissions.hasMembership(principal, tenantId, slug)) {
            throw new AccessDeniedException("Tenant membership required");
        }
    }

    public void requirePermission(
            Authentication authentication,
            HttpSession session,
            long tenantId,
            String permission) {
        var principal = activePrincipal(authentication, session, tenantId);
        if (!allows(principal, tenantId, permission)) {
            throw new AccessDeniedException("Tenant permission required");
        }
    }

    List<String> platformRoles(AccountPrincipal principal, long tenantId) {
        return permissions.platformRoles(principal, tenantId);
    }

    List<String> permissions(AccountPrincipal principal, long tenantId) {
        return permissions.findPermissions(principal, tenantId)
                .stream()
                .filter(key -> plugins.permissionOwner(key).isPresent())
                .toList();
    }

    boolean allows(AccountPrincipal principal, long tenantId, String permission) {
        return plugins.permissionOwner(permission)
                .map(slug -> permissions.hasPermission(principal, tenantId, slug, permission))
                .orElse(false);
    }

    private AccountPrincipal activePrincipal(
            Authentication authentication,
            HttpSession session,
            long tenantId) {
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AccountPrincipal principal)
                || principal.bizId() == null || session == null
                || !Long.valueOf(tenantId).equals(session.getAttribute(ACTIVE_TENANT))) {
            throw new AccessDeniedException("Active tenant required");
        }

        return principal;
    }
}
