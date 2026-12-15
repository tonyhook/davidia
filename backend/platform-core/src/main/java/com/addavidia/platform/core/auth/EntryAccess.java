package com.addavidia.platform.core.auth;

import java.util.Optional;

import org.springframework.stereotype.Component;

@Component
class EntryAccess {
    private final UserRepository users;

    EntryAccess(UserRepository users) {
        this.users = users;
    }

    Optional<Credentials> login(String username) {
        return users.findGlobalCredentials(username);
    }

    Optional<CurrentUserProfile> profile(AccountPrincipal principal) {
        return users.findGlobalProfile(principal.userId(), principal.sessionVersion());
    }
}
