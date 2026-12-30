package cc.tonyhook.davidia.core.tenant;

import cc.tonyhook.davidia.core.auth.AccountPrincipal;
import cc.tonyhook.davidia.core.auth.EntryAccess;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.plugin.PluginAccess.BusinessUser;
import cc.tonyhook.davidia.core.plugin.PluginAccess.TenantMember;
import cc.tonyhook.davidia.core.tenant.AccessManagement.Actor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class WorkspaceAccess {
    private final HttpServletRequest request;
    private final AccessManagement access;

    WorkspaceAccess(HttpServletRequest request, AccessManagement access) {
        this.request = request;
        this.access = access;
    }

    public BusinessUser requireBusinessUser(BusinessPlugin plugin, Permission permission) {
        var actor = current();
        if (actor.active() != null) {
            throw new AccessDeniedException("Business workspace required");
        }

        requirePermission(actor, plugin, permission);
        return new BusinessUser(actor.bizId(), actor.userId());
    }

    public TenantMember requireTenantMember(BusinessPlugin plugin, long tenantId) {
        var actor = tenant(tenantId);
        if (!access.activePlugin(actor).equals(plugin.descriptor().slug())) {
            throw new AccessDeniedException("Plugin unavailable");
        }

        return new TenantMember(
                actor.bizId(),
                actor.userId(),
                tenantId,
                actor.active().memberId());
    }

    public TenantMember requireTenantMember(
            BusinessPlugin plugin,
            long tenantId,
            Permission permission) {
        var actor = tenant(tenantId);
        requirePermission(actor, plugin, permission);

        return new TenantMember(
                actor.bizId(),
                actor.userId(),
                tenantId,
                actor.active().memberId());
    }

    private void requirePermission(
            Actor actor,
            BusinessPlugin plugin,
            Permission permission) {
        String key = plugin.descriptor().slug() + ":" + permission.key();
        var granted = access.effective(actor).get(key);
        if (granted == null || granted.scope() != permission.scope()) {
            throw new AccessDeniedException("Plugin permission required");
        }
    }

    private Actor tenant(long tenantId) {
        var actor = current();
        if (actor.active() == null || actor.active().tenantId() != tenantId) {
            throw new AccessDeniedException("Tenant workspace required");
        }

        return actor;
    }

    private Actor current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        var session = request.getSession(false);
        if (session == null || auth == null || !auth.isAuthenticated()
                || !(auth.getPrincipal() instanceof AccountPrincipal account)
                || account.bizId() == null) {
            throw new AccessDeniedException("Business entry required");
        }

        var active = (Workspaces.Scope) session.getAttribute(EntryAccess.ACTIVE_TENANT);
        return new Actor(account.bizId(), account.userId(), active);
    }
}
