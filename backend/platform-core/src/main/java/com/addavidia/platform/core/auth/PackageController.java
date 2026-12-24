package com.addavidia.platform.core.auth;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/packages")
@PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null")
class PackageController {
    private final GrantService service;

    PackageController(GrantService service) {
        this.service = service;
    }

    @GetMapping
    public GrantService.Catalog list(@AuthenticationPrincipal AccountPrincipal actor) {
        return service.list(actor.bizId(), null);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public long create(
            @AuthenticationPrincipal AccountPrincipal actor,
            @RequestBody GrantService.Edit input) {
        return service.save(actor, null, null, input);
    }

    @PutMapping("/{id}")
    public long update(
            @AuthenticationPrincipal AccountPrincipal actor,
            @PathVariable long id,
            @RequestBody GrantService.Edit input) {
        return service.save(actor, null, id, input);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    void duplicate() {
    }
}
