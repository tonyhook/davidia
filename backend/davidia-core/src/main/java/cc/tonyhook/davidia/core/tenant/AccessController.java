package cc.tonyhook.davidia.core.tenant;

import java.util.Map;

import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.tenant.AccessManagement.Actor;
import cc.tonyhook.davidia.core.tenant.AccessManagement.EditGrants;
import cc.tonyhook.davidia.core.tenant.AccessManagement.EditGroup;
import cc.tonyhook.davidia.core.tenant.AccessManagement.EditRole;
import cc.tonyhook.davidia.core.tenant.AccessRepository.Kind;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

@RestController
@RequestMapping({"/api/access", "/api/workspaces/{tenantId}/access"})
@PreAuthorize("""
        principal.bizId() != null and #bizId == principal.bizId() and #userId == principal.userId()
        and ((#tenantId == null and #active == null and hasRole('BIZ_ADMIN'))
          or (#tenantId != null and #active != null and #tenantId == #active.tenantId()))
        """)
class AccessController {
    private final AccessManagement service;

    AccessController(AccessManagement service) {
        this.service = service;
    }

    @GetMapping("/roles")
    AccessManagement.Roles roles(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId) {
        return service.roles(new Actor(bizId, userId, active));
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    void createRole(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @RequestBody EditRole input) {
        service.saveRole(new Actor(bizId, userId, active), null, input);
    }

    @PutMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void updateRole(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long id,
            @RequestBody EditRole input) {
        service.saveRole(new Actor(bizId, userId, active), id, input);
    }

    @DeleteMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteRole(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long id,
            @RequestParam long version) {
        service.delete(new Actor(bizId, userId, active), Kind.ROLE, id, version);
    }

    @GetMapping("/groups")
    AccessManagement.Groups groups(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId) {
        return service.groups(new Actor(bizId, userId, active));
    }

    @PostMapping("/groups")
    @ResponseStatus(HttpStatus.CREATED)
    void createGroup(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @RequestBody EditGroup input) {
        service.saveGroup(new Actor(bizId, userId, active), null, input);
    }

    @PutMapping("/groups/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void updateGroup(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long id,
            @RequestBody EditGroup input) {
        service.saveGroup(new Actor(bizId, userId, active), id, input);
    }

    @DeleteMapping("/groups/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteGroup(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long id,
            @RequestParam long version) {
        service.delete(new Actor(bizId, userId, active), Kind.GROUP, id, version);
    }

    @GetMapping("/roles/{id}/grants")
    AccessManagement.Grants grants(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long id) {
        return service.grants(new Actor(bizId, userId, active), id);
    }

    @PutMapping("/roles/{id}/grants")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void assign(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId,
            @PathVariable long id,
            @RequestBody EditGrants input) {
        service.assign(new Actor(bizId, userId, active), id, input);
    }

    @GetMapping("/permissions")
    @PreAuthorize("""
            principal.bizId() != null and #bizId == principal.bizId() and #userId == principal.userId()
            and ((#tenantId == null and #active == null)
              or (#tenantId != null and #active != null and #tenantId == #active.tenantId()))
            """)
    Map<String, Permission> permissions(
            @PathVariable(required = false) Long tenantId,
            @SessionAttribute(name = WorkspaceController.ACTIVE, required = false) Workspaces.Scope active,
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long userId) {
        return service.effective(new Actor(bizId, userId, active));
    }
}
