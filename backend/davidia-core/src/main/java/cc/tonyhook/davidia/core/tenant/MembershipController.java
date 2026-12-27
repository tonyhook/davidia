package cc.tonyhook.davidia.core.tenant;

import java.util.List;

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
@RequestMapping("/api/workspaces/{tenantId}/members")
@PreAuthorize("principal.bizId() != null and #active != null and #active.tenantId() == #tenantId")
class MembershipController {
    private final MembershipService service;

    MembershipController(MembershipService service) {
        this.service = service;
    }

    @GetMapping
    List<MemberRepository.Member> members(
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId) {
        return service.list(active, userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void create(
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @RequestBody CreateAccount input) {
        service.create(active, userId, input);
    }
}
