package com.addavidia.platform.core.auth;

import java.security.Principal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CurrentUserController {
    private final UserService users;

    CurrentUserController(UserService users) {
        this.users = users;
    }

    @GetMapping("/api/me")
    CurrentUserProfile me(Principal principal) {
        return users.currentUser(principal.getName());
    }
}
