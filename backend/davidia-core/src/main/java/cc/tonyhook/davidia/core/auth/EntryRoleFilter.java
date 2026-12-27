package cc.tonyhook.davidia.core.auth;

import java.io.IOException;
import java.util.Collection;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

final class EntryRoleFilter extends OncePerRequestFilter {
    private final RequestMatcher api;
    private final EntryAccess access;

    EntryRoleFilter(RequestMatcher api, EntryAccess access) {
        this.api = api;
        this.access = access;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !api.matches(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        var original = SecurityContextHolder.getContext();
        var authentication = original.getAuthentication();
        var available = access.roles(authentication, request.getServerName())
                .orElseThrow(() -> new AccessDeniedException("Entry access required"));

        var session = request.getSession(false);
        Set<PlatformRole> roles = session != null
                && session.getAttribute(EntryAccess.ACTIVE_TENANT) != null
                        ? Set.of()
                        : available;

        var current = authentication.toBuilder()
                .authorities(authorities -> refreshRoles(authorities, roles))
                .build();

        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(current);
        SecurityContextHolder.setContext(context);

        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.setContext(original);
        }
    }

    private void refreshRoles(
            Collection<GrantedAuthority> authorities,
            Set<PlatformRole> roles) {
        for (var role : PlatformRole.values()) {
            authorities.remove(role.authority());
        }
        roles.forEach(role -> authorities.add(role.authority()));
    }
}
