package cc.tonyhook.davidia.core.tenant;

import java.util.List;

import cc.tonyhook.davidia.core.tenant.TenantManagement.AppointAdministrator;
import cc.tonyhook.davidia.core.tenant.TenantManagement.CreateEntry;
import cc.tonyhook.davidia.core.tenant.TenantManagement.CreateTenant;
import cc.tonyhook.davidia.core.tenant.TenantManagement.EditEntry;
import cc.tonyhook.davidia.core.tenant.TenantManagement.EditTenant;
import cc.tonyhook.davidia.core.tenant.TenantManagement.Tenant;
import cc.tonyhook.davidia.core.tenant.TenantManagement.TenantEntry;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tenants")
@PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null and #bizId == principal.bizId()")
class TenantManagementController {
    private final TenantManagementService service;

    TenantManagementController(TenantManagementService service) {
        this.service = service;
    }

    @GetMapping("/entries")
    public List<TenantEntry> entries(
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.listEntries(bizId);
    }

    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    public TenantEntry createEntry(
            @RequestBody CreateEntry input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.createEntry(bizId, input);
    }

    @PutMapping("/entries/{namespaceId}")
    public TenantEntry editEntry(
            @PathVariable long namespaceId,
            @RequestBody EditEntry input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.updateEntry(bizId, namespaceId, input);
    }

    @GetMapping("/entries/{namespaceId}/candidates")
    public List<TenantManagement.Candidate> candidates(
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @PathVariable long namespaceId) {
        return service.candidates(bizId, namespaceId);
    }

    @GetMapping
    public List<Tenant> tenants(@AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.list(bizId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Tenant createTenant(
            @RequestBody CreateTenant input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.create(bizId, input);
    }

    @PutMapping("/{id}")
    public Tenant editTenant(
            @PathVariable long id,
            @RequestBody EditTenant input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.update(bizId, id, input);
    }

    @PostMapping("/{id}/administrator")
    public Tenant recover(
            @PathVariable long id,
            @RequestBody AppointAdministrator input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.recover(bizId, id, input);
    }
}
