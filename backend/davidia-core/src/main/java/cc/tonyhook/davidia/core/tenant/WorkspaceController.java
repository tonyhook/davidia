package cc.tonyhook.davidia.core.tenant;

import java.util.List;

import cc.tonyhook.davidia.core.auth.EntryAccess;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workspaces")
@PreAuthorize("principal.bizId() != null")
class WorkspaceController {
    static final String ACTIVE = EntryAccess.ACTIVE_TENANT;

    record Selection(Long active, List<Workspaces.Workspace> memberships) {
    }

    private final Workspaces workspaces;

    WorkspaceController(Workspaces workspaces) {
        this.workspaces = workspaces;
    }

    @GetMapping
    Selection list(
            @AuthenticationPrincipal(expression = "userId") long userId,
            HttpServletRequest request) {
        var session = request.getSession();
        var selected = session.getAttribute(ACTIVE);
        var memberships = workspaces.list(userId);
        var items = memberships.stream().map(Workspaces.Membership::workspace).toList();

        if (selected == null) {
            return new Selection(null, items);
        }
        if (selected instanceof Workspaces.Scope scope
                && memberships.stream().anyMatch(item -> item.scope().equals(scope))) {
            return new Selection(scope.tenantId(), items);
        }

        request.changeSessionId();
        session.removeAttribute(ACTIVE);
        return new Selection(null, items);
    }

    @PostMapping("/{tenantId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void enter(
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long tenantId,
            HttpServletRequest request) {
        var scope = workspaces.requireScope(userId, tenantId);

        request.changeSessionId();
        request.getSession().setAttribute(ACTIVE, scope);
    }

    @PostMapping("/{tenantId}/exit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void exit(
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long tenantId,
            HttpServletRequest request) {
        var session = request.getSession();
        if (!(session.getAttribute(ACTIVE) instanceof Workspaces.Scope scope)
                || scope.tenantId() != tenantId) {
            throw new ResourceConflictException();
        }
        workspaces.requireBusinessAccount(userId);

        request.changeSessionId();
        session.removeAttribute(ACTIVE);
    }
}
