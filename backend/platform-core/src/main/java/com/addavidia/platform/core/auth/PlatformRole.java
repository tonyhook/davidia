package com.addavidia.platform.core.auth;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

enum PlatformRole {
    GLOBAL_ADMIN,
    BIZ_ADMIN;

    private final SimpleGrantedAuthority authority = new SimpleGrantedAuthority(
            "ROLE_" + name());

    SimpleGrantedAuthority authority() {
        return authority;
    }
}
