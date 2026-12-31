package cc.tonyhook.davidia.core.tenant;

import cc.tonyhook.davidia.core.tenant.AccessManagement.Actor;
import cc.tonyhook.davidia.core.tenant.ConsumerManagement.Edit;
import cc.tonyhook.davidia.core.tenant.ConsumerManagement.State;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

@RestController
@RequestMapping("/api/workspaces/{tenantId}/consumer-access")
class ConsumerController {
    private final ConsumerManagement consumers;

    ConsumerController(ConsumerManagement consumers) {
        this.consumers = consumers;
    }

    @GetMapping
    @PreAuthorize("principal.bizId() != null and #active != null and #active.tenantId() == #tenantId")
    State read(
            @RequestParam(required = false) String key,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return consumers.read(new Actor(bizId, userId, active), key);
    }

    @PutMapping
    @PreAuthorize("principal.bizId() != null and #active != null and #active.tenantId() == #tenantId")
    void save(
            @RequestBody Edit edit,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        consumers.save(new Actor(bizId, userId, active), edit);
    }
}
