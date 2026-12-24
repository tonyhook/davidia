package com.addavidia.platform.core.auth;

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
@RequestMapping("/api/tenants/{tenantId}/roles")
@RequireTenantRole(TenantPlatformRole.TENANT_ADMIN)
class TenantRoleController {
    private final GrantService service;

    TenantRoleController(GrantService service) {
        this.service = service;
    }

    @GetMapping
    public GrantService.Catalog list(TenantScope scope) {
        return service.list(scope.bizId(), scope.tenantId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public long create(
            @AuthenticationPrincipal AccountPrincipal actor,
            TenantScope scope,
            @RequestBody GrantService.Edit input) {
        return service.save(actor, scope.tenantId(), null, input);
    }

    @PutMapping("/{id}")
    public long update(
            @AuthenticationPrincipal AccountPrincipal actor,
            TenantScope scope,
            @PathVariable long id,
            @RequestBody GrantService.Edit input) {
        return service.save(actor, scope.tenantId(), id, input);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    void duplicate() {
    }
}
