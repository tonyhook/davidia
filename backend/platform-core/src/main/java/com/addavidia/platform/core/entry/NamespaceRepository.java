package com.addavidia.platform.core.entry;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class NamespaceRepository {
    private final JdbcClient jdbc;

    public NamespaceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long insertPrimaryNamespace(long bizId) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO iam_namespace(biz_id, is_primary) VALUES (?, TRUE)")
                .param(bizId)
                .update(keys, "id");
        return keys.getKey().longValue();
    }

    public Optional<Long> findPrimary(long bizId) {
        return jdbc.sql("SELECT id FROM iam_namespace WHERE biz_id = ? AND is_primary")
                .param(bizId)
                .query(Long.class)
                .optional();
    }

    public Optional<Long> findForTenant(long bizId, long tenantId) {
        return jdbc.sql("""
                SELECT n.id
                FROM iam_namespace n
                JOIN tenant_info t ON t.namespace_id = n.id
                WHERE n.biz_id = ? AND t.id = ?
                """)
                .param(bizId)
                .param(tenantId)
                .query(Long.class)
                .optional();
    }

    // Serialize administrative changes even when several tenants share an account.
    public void lock(long namespaceId) {
        jdbc.sql("SELECT id FROM iam_namespace WHERE id = ? FOR UPDATE")
                .param(namespaceId)
                .query(Long.class)
                .single();
    }
}
