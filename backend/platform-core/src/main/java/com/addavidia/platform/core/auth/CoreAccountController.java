package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.entry.EntryResolver;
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
@RequestMapping("/api/accounts")
@PreAuthorize("hasRole('GLOBAL_ADMIN') and principal.bizId() == null")
class CoreAccountController {
    private final AccountManagementService service;
    private final EntryResolver entries;

    CoreAccountController(AccountManagementService service, EntryResolver entries) {
        this.service = service;
        this.entries = entries;
    }

    @GetMapping
    public List<ManagedAccount> list(@AuthenticationPrincipal AccountPrincipal actor) {
        return service.list(actor, namespaceId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ManagedAccount create(
            @AuthenticationPrincipal AccountPrincipal actor,
            @RequestBody ManagedAccount.Create input) {
        return service.create(actor, namespaceId(), input);
    }

    @PutMapping("/{id}")
    public ManagedAccount update(
            @AuthenticationPrincipal AccountPrincipal actor,
            @PathVariable long id,
            @RequestBody ManagedAccount.Change input) {
        return service.update(actor, namespaceId(), id, input);
    }

    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(
            @AuthenticationPrincipal AccountPrincipal actor,
            @PathVariable long id,
            @RequestBody ManagedAccount.Password input) {
        service.reset(actor, namespaceId(), id, input.password());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    void duplicate() {
    }

    private long namespaceId() {
        return entries.core().orElseThrow().namespaceId();
    }
}
