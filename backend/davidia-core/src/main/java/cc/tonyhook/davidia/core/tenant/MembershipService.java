package cc.tonyhook.davidia.core.tenant;

import java.util.List;

import cc.tonyhook.davidia.core.auth.AccountProvisioner;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MembershipService {
    private final MemberRepository members;
    private final TenantRepository tenants;
    private final AccountProvisioner accounts;

    MembershipService(
            MemberRepository members,
            TenantRepository tenants,
            AccountProvisioner accounts) {
        this.members = members;
        this.tenants = tenants;
        this.accounts = accounts;
    }

    List<MemberRepository.Member> list(Workspaces.Scope scope, long userId) {
        members.requireAdministrator(scope, userId, false);
        return members.members(scope.tenantId());
    }

    @Transactional
    public void create(Workspaces.Scope scope, long userId, CreateAccount input) {
        var admin = members.requireAdministrator(scope, userId, true);

        long tenantId = scope.tenantId();
        try {
            long id = accounts.createTenantAccount(admin.namespaceId(),
                    tenantId,
                    input.username(),
                    input.password());
            tenants.insertMember(admin.namespaceId(), tenantId, id);
        } catch (DuplicateKeyException duplicate) {
            throw new ResourceConflictException();
        }
    }
}
