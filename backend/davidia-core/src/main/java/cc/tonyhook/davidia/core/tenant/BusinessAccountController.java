package cc.tonyhook.davidia.core.tenant;

import java.util.List;

import cc.tonyhook.davidia.core.tenant.BusinessAccounts.ChangeAccountStatus;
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
@RequestMapping("/api/business-accounts")
@PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null and #bizId == principal.bizId()")
class BusinessAccountController {
    private final BusinessAccounts accounts;

    BusinessAccountController(BusinessAccounts accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    List<BusinessAccounts.Account> list(
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return accounts.list(bizId);
    }

    @PostMapping("/entries/{namespaceId}")
    @ResponseStatus(HttpStatus.CREATED)
    void create(
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @PathVariable long namespaceId,
            @RequestBody CreateAccount input) {
        accounts.create(bizId, namespaceId, input);
    }

    @PutMapping("/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeStatus(
            @AuthenticationPrincipal(expression = "bizId") Long bizId,
            @AuthenticationPrincipal(expression = "userId") long actorId,
            @PathVariable long id,
            @RequestBody ChangeAccountStatus input) {
        accounts.changeStatus(bizId, actorId, id, input);
    }
}
