package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.entry.NamespaceRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class TenantMemberService {
    private final NamespaceRepository namespaces;
    private final AccountDirectoryRepository directory;
    private final AccountProvisioner accounts;
    private final TenantRepository tenants;
    private final PasswordService passwords;

    TenantMemberService(
            NamespaceRepository namespaces,
            AccountDirectoryRepository directory,
            AccountProvisioner accounts,
            TenantRepository tenants,
            PasswordService passwords) {
        this.namespaces = namespaces;
        this.directory = directory;
        this.accounts = accounts;
        this.tenants = tenants;
        this.passwords = passwords;
    }

    List<ManagedAccount> list(AccountPrincipal actor, long tenantId) {
        return directory.findMembers(namespaceId(actor), tenantId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ManagedAccount create(
            AccountPrincipal actor,
            long tenantId,
            ManagedAccount.Create input) {
        long namespaceId = namespaceId(actor);
        namespaces.lock(namespaceId);
        long id = accounts
                .createAccount(namespaceId, input.username(), input.password(), tenantId);
        tenants.insertMember(namespaceId, tenantId, id);
        return ManagedAccount.find(directory.findMembers(namespaceId, tenantId), id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reset(AccountPrincipal actor, long tenantId, long id, String password) {
        long namespaceId = namespaceId(actor);
        namespaces.lock(namespaceId);
        var target = ManagedAccount.find(directory.findMembers(namespaceId, tenantId), id);
        target.checkPasswordReset(actor.userId());
        passwords.reset(id, directory.sessionVersion(id), password);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ManagedAccount update(
            AccountPrincipal actor,
            long tenantId,
            long id,
            ManagedAccount.Change input) {
        long namespaceId = namespaceId(actor);
        namespaces.lock(namespaceId);
        var members = directory.findMembers(namespaceId, tenantId);
        var target = ManagedAccount.find(members, id);
        target.checkChange(input, members);
        switch (input.attribute()) {
            case ENABLED -> directory.enable(id, input.value());
            case MEMBERSHIP -> directory.enableMember(target.memberId(), input.value());
            case ADMINISTRATOR -> {
                if (input.value() == target.administrator()) {
                    return target;
                }
                if (input.value()) {
                    tenants.grantRole(target.memberId(), TenantPlatformRole.TENANT_ADMIN);
                } else {
                    directory.revokeTenant(target.memberId());
                }
            }
        }
        return ManagedAccount.find(directory.findMembers(namespaceId, tenantId), id);
    }

    private long namespaceId(AccountPrincipal actor) {
        return directory.findNamespace(actor.userId())
                .orElseThrow(() -> new AccessDeniedException("Account namespace required"));
    }
}
