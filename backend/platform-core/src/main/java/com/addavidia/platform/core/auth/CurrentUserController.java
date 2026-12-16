package com.addavidia.platform.core.auth;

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

    CurrentUserController(EntryAccess access) {
        this.access = access;
    }

    @GetMapping
    CurrentUserProfile me(
            @AuthenticationPrincipal AccountPrincipal principal,
            HttpServletRequest request) {
        return access.profile(principal, request.getServerName())
                .orElseThrow(() -> new AccessDeniedException("Invalid account session"));
    }
}
