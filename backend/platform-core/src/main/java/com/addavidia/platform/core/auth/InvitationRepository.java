package com.addavidia.platform.core.auth;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class InvitationRepository {
    private final JdbcClient jdbc;

    InvitationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void insert(byte[] digest, long tenant, long user, long expires) {
        jdbc.sql("""
                INSERT INTO tenant_invitation(token_digest, tenant_id,
                    issuer_member_id, expires_at)
                SELECT ?, tenant_id, id, ?
                FROM tenant_member
                WHERE tenant_id = ? AND user_id = ?
                """)
                .param(digest)
                .param(expires)
                .param(tenant)
                .param(user)
                .update();
    }

    Optional<Long> eligibleTenant(byte[] digest, AccountPrincipal actor, long now) {
        return jdbc.sql("""
                SELECT t.id
                FROM tenant_invitation i
                JOIN tenant_info t ON t.id = i.tenant_id
                JOIN iam_namespace n ON n.id = t.namespace_id
                JOIN biz_domain b ON b.id = n.biz_id
                JOIN tenant_member m ON m.id = i.issuer_member_id
                JOIN iam_user issuer ON issuer.id = m.user_id
                JOIN tenant_platform_role_grant g ON g.member_id = m.id
                JOIN iam_user u ON u.namespace_id = t.namespace_id
                WHERE i.token_digest = ? AND i.expires_at > ? AND t.enabled
                  AND b.id = ? AND b.enabled
                  AND m.enabled AND issuer.enabled AND g.role_code = 'TENANT_ADMIN'
                  AND u.id = ? AND u.enabled
                  AND u.owner_tenant_id IS NULL
                  AND NOT EXISTS (
                      SELECT 1 FROM tenant_member x
                      WHERE x.tenant_id = t.id AND x.user_id = u.id
                  )
                """)
                .param(digest)
                .param(now)
                .param(actor.bizId())
                .param(actor.userId())
                .query(Long.class)
                .optional();
    }

    boolean consume(byte[] digest) {
        return jdbc.sql("DELETE FROM tenant_invitation WHERE token_digest = ?")
                .param(digest)
                .update() == 1;
    }
}
