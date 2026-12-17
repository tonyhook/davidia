package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.auth.TenantManagement.CreateTenant;
import com.addavidia.platform.core.auth.TenantManagement.EditTenant;
import com.addavidia.platform.core.auth.TenantManagement.Tenant;
import com.addavidia.platform.core.auth.TenantManagement.TenantEntry;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null")
class TenantManagementController {
    private final TenantManagementService service;

    TenantManagementController(TenantManagementService service) {
        this.service = service;
    }

    @GetMapping("/entries")
    public List<TenantEntry> entries(@AuthenticationPrincipal AccountPrincipal principal) {
        return service.listEntries(principal.bizId());
    }

    @GetMapping("/tenants")
    public List<Tenant> tenants(@AuthenticationPrincipal AccountPrincipal principal) {
        return service.list(principal.bizId());
    }

    @PostMapping("/tenants")
    @ResponseStatus(HttpStatus.CREATED)
    public Tenant createTenant(
            @RequestBody CreateTenant input,
            @AuthenticationPrincipal AccountPrincipal principal) {
        return service.create(principal.bizId(), input);
    }

    @PutMapping("/tenants/{id}")
    public Tenant editTenant(
            @PathVariable long id,
            @RequestBody EditTenant input,
            @AuthenticationPrincipal AccountPrincipal principal) {
        return service.update(principal.bizId(), id, input);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ProblemDetail duplicate() {
        return ProblemDetail.forStatus(HttpStatus.CONFLICT);
    }
}
