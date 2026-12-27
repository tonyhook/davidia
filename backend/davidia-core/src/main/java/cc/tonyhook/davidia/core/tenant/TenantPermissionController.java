package cc.tonyhook.davidia.core.tenant;

import java.util.Map;

import cc.tonyhook.davidia.core.plugin.Permission;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

@RestController
class TenantPermissionController {
    private final MemberRepository members;
    private final TenantPackages packages;

    TenantPermissionController(MemberRepository members, TenantPackages packages) {
        this.members = members;
        this.packages = packages;
    }

    @GetMapping("/api/workspaces/{tenantId}/permissions")
    @PreAuthorize("principal.bizId() != null and #active != null and #active.tenantId() == #tenantId")
    Map<String, Permission> permissions(
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        members.requireAdministrator(active, userId, false);

        return packages.available(bizId, tenantId);
    }
}
