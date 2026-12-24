package com.addavidia.platform.core.auth;

import com.addavidia.platform.core.auth.InvitationService.Invitation;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class InvitationController {
    private final InvitationService invitations;

    InvitationController(InvitationService invitations) {
        this.invitations = invitations;
    }

    @PostMapping("/tenants/{tenantId}/invitations")
    @RequireTenantRole(TenantPlatformRole.TENANT_ADMIN)
    Invitation issue(@AuthenticationPrincipal AccountPrincipal actor, TenantScope scope) {
        return invitations.issue(actor, scope.tenantId());
    }

    @PostMapping("/me/invitations")
    long accept(
            @AuthenticationPrincipal AccountPrincipal actor,
            @RequestBody Invitation invitation) {
        return invitations.accept(actor, invitation);
    }
}
