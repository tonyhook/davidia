package com.addavidia.platform.core.auth;

import java.util.Set;

record CurrentUserProfile(long userId, String username, Long bizId, String entryName,
        Set<PlatformRole> platformRoles) {
    CurrentUserProfile {
        platformRoles = Set.copyOf(platformRoles);
    }
}
