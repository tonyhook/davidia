package com.addavidia.platform.core.auth;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
class CurrentUserController {
    private final EntryAccess access;
    private final TenantRepository tenants;

    CurrentUserController(EntryAccess access, TenantRepository tenants) {
        this.access = access;
        this.tenants = tenants;
    }

    @GetMapping
    CurrentUserProfile me(
            @AuthenticationPrincipal AccountPrincipal principal,
            HttpServletRequest request) {
        return access.profile(principal, request.getServerName())
                .orElseThrow(() -> new AccessDeniedException("Invalid account session"));
    }

    @GetMapping("/tenants")
    List<AccessibleTenant> tenants(@AuthenticationPrincipal AccountPrincipal principal) {
        if (principal.bizId() == null) {
            return List.of();
        }
        return tenants.findForMember(principal.bizId(), principal.userId());
    }
}
