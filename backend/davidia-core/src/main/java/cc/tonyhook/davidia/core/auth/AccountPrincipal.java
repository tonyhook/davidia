package cc.tonyhook.davidia.core.auth;

import java.io.Serializable;
import java.security.Principal;

public record AccountPrincipal(long userId, Long bizId,
        long sessionVersion, long bizSessionVersion) implements Principal, Serializable {
    @Override
    public String getName() {
        return Long.toString(userId);
    }
}
