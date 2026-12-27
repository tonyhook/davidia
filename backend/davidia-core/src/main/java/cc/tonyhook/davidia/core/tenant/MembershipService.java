package cc.tonyhook.davidia.core.tenant;

import java.util.List;

import cc.tonyhook.davidia.core.auth.AccountProvisioner;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MembershipService {
    enum Change {
        APPOINT,
        REVOKE,
        SUSPEND,
        RESTORE
    }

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

    @Transactional
    public boolean change(Workspaces.Scope scope, long userId, long memberId, Change change) {
        long tenant = scope.tenantId();
        tenants.lockEnabled(tenant);
        var actor = members.requireAdministrator(scope, userId, true);
        boolean enabled = members.lockMember(tenant, memberId);
        var administrators = tenants.lockAdministrators(tenant);

        if ((change == Change.REVOKE || change == Change.SUSPEND)
                && administrators.size() == 1 && administrators.contains(memberId)) {
            throw new ResourceConflictException();
        }

        switch (change) {
            case APPOINT -> {
                if (!enabled) {
                    throw new ResourceConflictException();
                }
                if (!administrators.contains(memberId)) {
                    tenants.grantRole(memberId, TenantPlatformRole.TENANT_ADMIN);
                }
            }
            case REVOKE -> members.revokeAdministrator(memberId);
            case SUSPEND, RESTORE -> members.changeStatus(memberId, change == Change.RESTORE);
        }

        return actor.memberId() == memberId;
    }
}
