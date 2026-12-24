package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.entry.NamespaceRepository;
import com.addavidia.platform.core.error.ResourceConflictException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class AdministratorService {
    private final NamespaceRepository namespaces;
    private final AccountDirectoryRepository directory;
    private final AccountProvisioner accounts;
    private final PasswordService passwords;

    AdministratorService(
            NamespaceRepository namespaces,
            AccountDirectoryRepository directory,
            AccountProvisioner accounts,
            PasswordService passwords) {
        this.namespaces = namespaces;
        this.directory = directory;
        this.accounts = accounts;
        this.passwords = passwords;
    }

    record Administrator(long id, String username) {
    }

    record Administrators(boolean vacant, List<Administrator> owned) {
    }

    Administrators list(AccountPrincipal actor, boolean tenant, long childId) {
        return administrators(childNamespace(actor, tenant, childId), tenant ? childId : null);
    }

    private long childNamespace(AccountPrincipal actor, boolean tenant, long id) {
        if (tenant != (actor.bizId() != null)) {
            throw denied();
        }
        return (actor.bizId() == null
                ? namespaces.findPrimary(id)
                : namespaces.findForTenant(actor.bizId(), id))
                .orElseThrow(ResourceNotFoundException::new);
    }

    private Administrators administrators(long namespaceId, Long tenantId) {
        var all = tenantId == null
                ? directory.findAccounts(namespaceId, PlatformRole.BIZ_ADMIN)
                : directory.findMembers(namespaceId, tenantId);
        return new Administrators(
                all.stream().noneMatch(ManagedAccount::activeAdministrator),
                all.stream()
                        .filter(a -> a.administrator() && !a.external())
                        .map(a -> new Administrator(a.id(), a.username()))
                        .toList());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reset(
            AccountPrincipal actor,
            boolean tenant,
            long childId,
            long userId,
            String password) {
        long namespaceId = childNamespace(actor, tenant, childId);
        namespaces.lock(namespaceId);
        if (administrators(namespaceId, tenant ? childId : null).owned()
                .stream()
                .noneMatch(a -> a.id() == userId)) {
            throw new ResourceNotFoundException();
        }
        passwords.reset(userId, directory.sessionVersion(userId), password);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void appoint(AccountPrincipal actor, long tenantId, Appointment input) {
        long namespaceId = childNamespace(actor, true, tenantId);
        namespaces.lock(namespaceId);
        if (!administrators(namespaceId, tenantId).vacant()) {
            throw new ResourceConflictException();
        }
        accounts.createTenantAdmin(namespaceId,
                tenantId,
                input.username(),
                input.password(),
                input.administratorId());
    }

    record Appointment(Long administratorId, String username, String password) {
        @Override
        public String toString() {
            return "Appointment[redacted]";
        }
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Account administration required");
    }
}
