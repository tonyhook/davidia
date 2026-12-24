package com.addavidia.platform.core.auth;

import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/tenants/{tenantId}/members")
@RequireTenantRole(TenantPlatformRole.TENANT_ADMIN)
class TenantMemberController {
    private final TenantMemberService service;

    TenantMemberController(TenantMemberService service) {
        this.service = service;
    }

    @GetMapping
    public List<ManagedAccount> list(
            @AuthenticationPrincipal AccountPrincipal actor,
            TenantScope scope) {
        return service.list(actor, scope.tenantId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ManagedAccount create(
            @AuthenticationPrincipal AccountPrincipal actor,
            TenantScope scope,
            @RequestBody ManagedAccount.Create input) {
        return service.create(actor, scope.tenantId(), input);
    }

    @PutMapping("/{id}")
    public ManagedAccount update(
            @AuthenticationPrincipal AccountPrincipal actor,
            TenantScope scope,
            @PathVariable long id,
            @RequestBody ManagedAccount.Change input) {
        return service.update(actor, scope.tenantId(), id, input);
    }

    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(
            @AuthenticationPrincipal AccountPrincipal actor,
            TenantScope scope,
            @PathVariable long id,
            @RequestBody ManagedAccount.Password input) {
        service.reset(actor, scope.tenantId(), id, input.password());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    void duplicate() {
    }
}
