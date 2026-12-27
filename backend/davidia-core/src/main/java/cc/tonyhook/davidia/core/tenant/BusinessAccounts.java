package cc.tonyhook.davidia.core.tenant;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.List;

import cc.tonyhook.davidia.core.auth.AccountProvisioner;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class BusinessAccounts {
    record Account(long id, String username, String host, boolean administrator,
            boolean enabled, long version) {
    }

    record ChangeAccountStatus(Boolean enabled, Long version) {
    }

    private final JdbcClient jdbc;
    private final AccountProvisioner provisioner;
    private final TenantRepository tenants;

    BusinessAccounts(
            JdbcClient jdbc,
            AccountProvisioner provisioner,
            TenantRepository tenants) {
        this.jdbc = jdbc;
        this.provisioner = provisioner;
        this.tenants = tenants;
    }

    List<Account> list(long bizId) {
        return jdbc.sql("""
                SELECT u.id, u.username, e.host, g.user_id IS NOT NULL AS administrator,
                       u.enabled, u.version
                FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                JOIN platform_entry e ON e.namespace_id = n.id
                LEFT JOIN platform_role_grant g
                  ON g.user_id = u.id AND n.is_primary AND g.role_code = 'BIZ_ADMIN'
                WHERE n.biz_id = ? AND u.owner_tenant_id IS NULL
                ORDER BY u.id DESC
                """).param(bizId).query(Account.class).list();
    }

    @Transactional
    public void create(long bizId, long namespaceId, CreateAccount input) {
        require(tenants.findEntries(bizId)
                .stream()
                .anyMatch(entry -> entry.namespaceId() == namespaceId));

        try {
            provisioner.createBusinessAccount(namespaceId, input.username(), input.password());
        } catch (DuplicateKeyException duplicate) {
            throw new ResourceConflictException();
        }
    }

    @Transactional
    public void changeStatus(long bizId, long actorId, long id, ChangeAccountStatus input) {
        if (actorId == id) {
            throw new AccessDeniedException("Cannot change your own account status");
        }
        require(input.enabled() != null && input.version() != null);

        var current = jdbc.sql("""
                SELECT u.enabled, u.version
                FROM iam_user u JOIN iam_namespace n ON n.id = u.namespace_id
                WHERE n.biz_id = ? AND u.id = ? AND u.owner_tenant_id IS NULL
                FOR UPDATE
                """)
                .param(bizId)
                .param(id)
                .query(ChangeAccountStatus.class)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
        if (!current.version().equals(input.version())) {
            throw new StaleVersionException();
        }
        if (current.enabled().equals(input.enabled())) {
            return;
        }

        jdbc.sql(
                """
                        UPDATE iam_user
                        SET enabled = ?, version = version + 1,
                            session_version = session_version + CASE WHEN ? THEN 0 ELSE 1 END
                        WHERE id = ?
                        """)
                .param(input.enabled())
                .param(input.enabled())
                .param(id)
                .update();
    }
}
