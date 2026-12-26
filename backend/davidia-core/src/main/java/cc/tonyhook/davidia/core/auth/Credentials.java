package cc.tonyhook.davidia.core.auth;

import java.util.List;
import java.util.Set;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

record Credentials(long userId, String username, String passwordHash, Long bizId,
        long sessionVersion, long bizSessionVersion,
        Set<PlatformRole> roles) implements UserDetails {
    Credentials {
        roles = Set.copyOf(roles);
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public List<SimpleGrantedAuthority> getAuthorities() {
        return roles.stream().map(PlatformRole::authority).toList();
    }

    AccountPrincipal principal() {
        return new AccountPrincipal(userId, bizId, sessionVersion, bizSessionVersion);
    }

    @Override
    public String toString() {
        return "Credentials[userId=" + userId + "]";
    }
}
