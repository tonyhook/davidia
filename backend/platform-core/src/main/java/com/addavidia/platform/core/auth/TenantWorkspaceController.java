package com.addavidia.platform.core.auth;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TenantWorkspaceController {
    private final TenantRepository tenants;
    private final TenantAccess access;

    TenantWorkspaceController(TenantRepository tenants, TenantAccess access) {
        this.tenants = tenants;
        this.access = access;
    }

    record Workspace(long tenantId, List<String> permissions, List<String> platformRoles) {
    }

    @PostMapping("/api/me/workspace/{tenantId}")
    Workspace open(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long tenantId,
            HttpServletRequest request) {
        if (principal.bizId() == null
                || tenants.findForMember(principal.bizId(), principal.userId())
                        .stream()
                        .noneMatch(tenant -> tenant.id() == tenantId)) {
            throw new AccessDeniedException("Tenant membership required");
        }

        var workspace = new Workspace(
                tenantId,
                access.permissions(principal, tenantId),
                access.platformRoles(principal, tenantId));
        var session = request.getSession();
        var previous = session.getAttribute(TenantAccess.ACTIVE_TENANT);
        if (previous != null && !previous.equals(tenantId)) {
            request.changeSessionId();
        }
        session.setAttribute(TenantAccess.ACTIVE_TENANT, tenantId);
        return workspace;
    }
}
