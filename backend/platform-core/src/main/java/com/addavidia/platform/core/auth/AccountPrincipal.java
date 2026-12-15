package com.addavidia.platform.core.auth;

import java.io.Serializable;
import java.security.Principal;

record AccountPrincipal(long userId, Long bizId,
        long sessionVersion) implements Principal, Serializable {
    @Override
    public String getName() {
        return Long.toString(userId);
    }
}
