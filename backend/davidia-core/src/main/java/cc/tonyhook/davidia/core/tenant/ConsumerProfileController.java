package cc.tonyhook.davidia.core.tenant;

import cc.tonyhook.davidia.core.plugin.ConsumerProfiles.Query;
import cc.tonyhook.davidia.core.tenant.AccessManagement.Actor;
import cc.tonyhook.davidia.core.tenant.ConsumerManagement.Profiles;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

@RestController
@RequestMapping("/api/workspaces/{tenantId}/consumer-profiles")
class ConsumerProfileController {
    private final ConsumerManagement consumers;

    ConsumerProfileController(ConsumerManagement consumers) {
        this.consumers = consumers;
    }

    @GetMapping
    @PreAuthorize("principal.bizId() != null and #active != null and #active.tenantId() == #tenantId")
    Profiles list(
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @PathVariable long tenantId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "key") String sort,
            @RequestParam(defaultValue = "false") boolean descending) {
        var query = new Query(search, page, size, sort, descending);
        return consumers.profiles(new Actor(bizId, userId, active), query);
    }
}
