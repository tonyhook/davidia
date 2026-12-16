package com.addavidia.platform.core.auth;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.addavidia.platform.core.entry.Entry;
import com.addavidia.platform.core.entry.EntryResolver;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public class EntryAccess {
    private final UserRepository users;
    private final EntryResolver entries;

    EntryAccess(UserRepository users, EntryResolver entries) {
        this.users = users;
        this.entries = entries;
    }

    Optional<Set<PlatformRole>> roles(Authentication auth, String host) {
        if (auth == null || !auth.isAuthenticated()
                || !(auth.getPrincipal() instanceof AccountPrincipal principal)) {
            return Optional.empty();
        }

        if (entries.isCoreHost(host)) {
            if (principal.bizId() != null) {
                return Optional.empty();
            }
            return users.findCoreRoles(principal.userId(), principal.sessionVersion());
        }
        if (principal.bizId() == null) {
            return Optional.empty();
        }
        return users.findBusinessRoles(principal.userId(),
                principal.bizId(),
                principal.sessionVersion(),
                EntryResolver.normalize(host));
    }

    Optional<CurrentUserProfile> profile(AccountPrincipal principal, String host) {
        return entries.resolve(host).flatMap(entry -> profile(principal, entry));
    }

    Optional<Credentials> login(String host, String username) {
        return entries.resolve(host)
                .flatMap(entry -> users.findCredentials(entry.namespaceId(), username));
    }

    private Optional<CurrentUserProfile> profile(AccountPrincipal principal, Entry entry) {
        return users
                .findProfile(principal.userId(),
                        entry.namespaceId(),
                        principal.sessionVersion())
                .filter(profile -> Objects.equals(profile.bizId(), principal.bizId()));
    }
}
