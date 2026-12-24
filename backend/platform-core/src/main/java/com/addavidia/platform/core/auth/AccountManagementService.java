package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.entry.NamespaceRepository;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountManagementService {
    private final NamespaceRepository namespaces;
    private final AccountDirectoryRepository directory;
    private final AccountProvisioner accounts;
    private final UserRepository users;
    private final TenantRepository tenants;
    private final PasswordService passwords;

    AccountManagementService(
            NamespaceRepository namespaces,
            AccountDirectoryRepository directory,
            AccountProvisioner accounts,
            UserRepository users,
            TenantRepository tenants,
            PasswordService passwords) {
        this.namespaces = namespaces;
        this.directory = directory;
        this.accounts = accounts;
        this.users = users;
        this.tenants = tenants;
        this.passwords = passwords;
    }

    List<ManagedAccount> list(AccountPrincipal actor, long namespaceId) {
        checkNamespace(actor, namespaceId);
        return directory.findAccounts(namespaceId, role(actor));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ManagedAccount create(
            AccountPrincipal actor,
            long namespaceId,
            ManagedAccount.Create input) {
        lock(actor, namespaceId);
        long id = accounts.createAccount(namespaceId, input.username(), input.password(), null);
        return ManagedAccount.find(directory.findAccounts(namespaceId, role(actor)), id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reset(AccountPrincipal actor, long namespaceId, long id, String password) {
        lock(actor, namespaceId);
        var target = ManagedAccount.find(directory.findAccounts(namespaceId, role(actor)), id);
        target.checkPasswordReset(actor.userId());
        passwords.reset(id, directory.sessionVersion(id), password);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ManagedAccount update(
            AccountPrincipal actor,
            long namespaceId,
            long id,
            ManagedAccount.Change input) {
        lock(actor, namespaceId);
        var role = role(actor);
        var all = directory.findAccounts(namespaceId, role);
        var target = ManagedAccount.find(all, id);
        target.checkChange(input, all);
        switch (input.attribute()) {
            case ENABLED -> directory.enable(id, input.value());
            case ADMINISTRATOR -> {
                if (actor.bizId() != null && !users.isPrimaryNamespace(namespaceId)) {
                    throw denied();
                }
                if (input.value() == target.administrator()) {
                    return target;
                }
                if (input.value()) {
                    users.grantRole(id, role);
                } else {
                    directory.revokePlatform(id, role);
                }
            }
            case MEMBERSHIP -> throw new InvalidInputException();
        }
        return ManagedAccount.find(directory.findAccounts(namespaceId, role), id);
    }

    private void checkNamespace(AccountPrincipal actor, long namespaceId) {
        if (actor.bizId() == null) {
            if (home(actor) != namespaceId) {
                throw denied();
            }
        } else if (tenants.findEntries(actor.bizId())
                .stream()
                .noneMatch(entry -> entry.namespaceId() == namespaceId)) {
            throw new ResourceNotFoundException();
        }
    }

    private void lock(AccountPrincipal actor, long target) {
        checkNamespace(actor, target);
        namespaces.lock(target);
    }

    private long home(AccountPrincipal actor) {
        return directory.findNamespace(actor.userId())
                .orElseThrow(AccountManagementService::denied);
    }

    private static PlatformRole role(AccountPrincipal actor) {
        return actor.bizId() == null ? PlatformRole.GLOBAL_ADMIN : PlatformRole.BIZ_ADMIN;
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Account administration required");
    }
}
