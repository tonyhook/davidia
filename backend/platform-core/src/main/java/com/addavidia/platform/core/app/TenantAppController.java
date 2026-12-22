package com.addavidia.platform.core.app;

import java.util.List;

import com.addavidia.platform.core.auth.RequireTenantRole;
import com.addavidia.platform.core.auth.TenantPlatformRole;
import com.addavidia.platform.core.auth.TenantScope;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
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
@RequireTenantRole(TenantPlatformRole.TENANT_ADMIN)
@RequestMapping("/api/tenants/{tenantId}/apps")
class TenantAppController {
    private final TenantAppService service;

    TenantAppController(TenantAppService service) {
        this.service = service;
    }

    @GetMapping
    List<TenantApp> list(TenantScope scope) {
        return service.list(scope);
    }

    @GetMapping("/{appId}")
    TenantApp get(
            TenantScope scope,
            @PathVariable long appId) {
        return service.get(scope, appId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TenantApp create(
            TenantScope scope,
            @RequestBody TenantApp.Create input) {
        return service.create(scope, input);
    }

    @PutMapping("/{appId}")
    TenantApp update(
            TenantScope scope,
            @PathVariable long appId,
            @RequestBody TenantApp.Edit input) {
        return service.update(scope, appId, input);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ProblemDetail duplicate() {
        return ProblemDetail.forStatus(HttpStatus.CONFLICT);
    }
}
