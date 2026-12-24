package com.addavidia.platform.core.auth;

import com.addavidia.platform.core.auth.AdministratorService.Administrators;
import com.addavidia.platform.core.auth.AdministratorService.Appointment;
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
class AdministratorController {
    private final AdministratorService service;

    AdministratorController(AdministratorService service) {
        this.service = service;
    }

    @GetMapping("/domains/{id}/administrators")
    @PreAuthorize("hasRole('GLOBAL_ADMIN') and principal.bizId() == null")
    public Administrators listBusinessAdministrators(
            @AuthenticationPrincipal AccountPrincipal actor,
            @PathVariable long id) {
        return service.list(actor, false, id);
    }

    @PutMapping("/domains/{id}/administrators/{userId}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('GLOBAL_ADMIN') and principal.bizId() == null")
    public void resetBusinessAdministrator(
            @AuthenticationPrincipal AccountPrincipal actor,
            @PathVariable long id,
            @PathVariable long userId,
            @RequestBody ManagedAccount.Password input) {
        service.reset(actor, false, id, userId, input.password());
    }

    @GetMapping("/tenants/{id}/administrators")
    @PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null")
    public Administrators listTenantAdministrators(
            @AuthenticationPrincipal AccountPrincipal actor,
            @PathVariable long id) {
        return service.list(actor, true, id);
    }

    @PutMapping("/tenants/{id}/administrators/{userId}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null")
    public void resetTenantAdministrator(
            @AuthenticationPrincipal AccountPrincipal actor,
            @PathVariable long id,
            @PathVariable long userId,
            @RequestBody ManagedAccount.Password input) {
        service.reset(actor, true, id, userId, input.password());
    }

    @PostMapping("/tenants/{id}/administrators")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null")
    public void appoint(
            @AuthenticationPrincipal AccountPrincipal actor,
            @PathVariable long id,
            @RequestBody Appointment input) {
        service.appoint(actor, id, input);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ProblemDetail duplicate() {
        var problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setProperty("code", "duplicateUsername");
        return problem;
    }
}
