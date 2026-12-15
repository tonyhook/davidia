package com.addavidia.platform.core.auth;

import java.util.Set;

record CurrentUserProfile(long userId, String username, Set<PlatformRole> platformRoles) {
    CurrentUserProfile {
        platformRoles = Set.copyOf(platformRoles);
    }
}
