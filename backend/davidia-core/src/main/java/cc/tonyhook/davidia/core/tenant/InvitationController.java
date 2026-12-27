package cc.tonyhook.davidia.core.tenant;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import cc.tonyhook.davidia.core.tenant.Invitations.CreateInvitation;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

@RestController
@RequestMapping("/api/workspaces/{tenantId}/invitations")
@PreAuthorize("principal.bizId() != null and #active != null and #active.tenantId() == #tenantId")
class InvitationController {
    record ReviewInvitation(Boolean approve) {
    }

    private final Invitations invitations;

    InvitationController(Invitations invitations) {
        this.invitations = invitations;
    }

    @GetMapping
    Invitations.Inbox list(
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId) {
        return invitations.list(active, userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Invitations.Link issue(
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @RequestBody CreateInvitation input) {
        return invitations.issue(active, userId, input);
    }

    @PostMapping("/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long id,
            @RequestBody ReviewInvitation input) {
        require(input.approve() != null);

        invitations.decide(active, userId, id, input.approve());
    }
}
