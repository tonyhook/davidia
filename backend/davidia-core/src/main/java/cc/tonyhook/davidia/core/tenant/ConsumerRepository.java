package cc.tonyhook.davidia.core.tenant;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import cc.tonyhook.davidia.core.plugin.ConsumerAccess.IdentityScope;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class ConsumerRepository {
    enum Kind {
        @JsonProperty("subject")
        SUBJECT("subject"),
        @JsonProperty("role")
        ROLE("role"),
        @JsonProperty("group")
        GROUP("group");

        final String suffix;

        Kind(String suffix) {
            this.suffix = suffix;
        }
    }

    record StoredSubject(long id, boolean enabled) {
    }

    private final JdbcClient jdbc;

    ConsumerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    long revision(long tenantId) {
        return jdbc.sql("SELECT COALESCE(MAX(id), 0) FROM consumer_change WHERE tenant_id = ?")
                .param(tenantId)
                .query(Long.class)
                .single();
    }

    Map<Long, ConsumerNode> roles(long tenantId) {
        return named(tenantId, Kind.ROLE);
    }

    Map<Long, ConsumerNode> groups(long tenantId) {
        var groups = named(tenantId, Kind.GROUP);
        return jdbc.sql("SELECT role_id, group_id FROM consumer_role_group WHERE tenant_id = ?")
                .param(tenantId)
                .query(rs -> {
                    while (rs.next()) {
                        groups.get(rs.getLong("group_id")).roles().add(rs.getLong("role_id"));
                    }
                    return groups;
                });
    }

    private Map<Long, ConsumerNode> named(long tenantId, Kind kind) {
        String sql = """
                SELECT n.id, n.name, p.permission_key
                FROM consumer_%1$s n
                LEFT JOIN consumer_%1$s_permission p ON p.tenant_id = n.tenant_id AND p.%1$s_id = n.id
                WHERE n.tenant_id = ?
                ORDER BY n.name, n.id, p.permission_key
                """
                .formatted(kind.suffix);
        return jdbc.sql(sql).param(tenantId).query(rs -> {
            var nodes = new LinkedHashMap<Long, ConsumerNode>();
            while (rs.next()) {
                long id = rs.getLong("id");
                String name = rs.getString("name");
                var node = nodes.computeIfAbsent(id,
                        ignored -> new ConsumerNode(id, null, name, true, true));

                String permission = rs.getString("permission_key");
                if (permission != null) {
                    node.permissions().add(permission);
                }
            }
            return nodes;
        });
    }

    Optional<StoredSubject> subject(long tenantId, IdentityScope scope, String key) {
        return jdbc.sql("""
                SELECT id, enabled FROM consumer_subject
                WHERE tenant_id = ? AND identity_scope = ? AND subject_key = ?
                """)
                .params(tenantId, scope.name(), key)
                .query(StoredSubject.class)
                .optional();
    }

    void loadGrants(long tenantId, ConsumerNode user) {
        var permissions = jdbc.sql("""
                SELECT permission_key FROM consumer_subject_permission
                WHERE tenant_id = ? AND subject_id = ?
                """).params(tenantId, user.id()).query(String.class).list();
        user.permissions().addAll(permissions);

        var roles = jdbc.sql("""
                SELECT role_id FROM consumer_role_subject
                WHERE tenant_id = ? AND subject_id = ?
                """).params(tenantId, user.id()).query(Long.class).list();
        user.roles().addAll(roles);

        var groups = jdbc.sql("""
                SELECT group_id FROM consumer_group_subject
                WHERE tenant_id = ? AND subject_id = ?
                """).params(tenantId, user.id()).query(Long.class).list();
        user.groups().addAll(groups);
    }

    boolean delete(long tenantId, Kind kind, long id) {
        String sql = "DELETE FROM consumer_" + kind.suffix + " WHERE tenant_id = ? AND id = ?";
        return jdbc.sql(sql).params(tenantId, id).update() == 1;
    }

    long insertSubject(long tenantId, IdentityScope scope, String key, boolean enabled) {
        return insert("""
                INSERT INTO consumer_subject(tenant_id, identity_scope, subject_key, enabled)
                VALUES (?, ?, ?, ?)
                """, tenantId, scope.name(), key, enabled);
    }

    long insertNamed(long tenantId, Kind kind, String name) {
        return insert(
                "INSERT INTO consumer_" + kind.suffix + " (tenant_id, name) VALUES (?, ?)",
                tenantId,
                name);
    }

    private long insert(String sql, Object... args) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql(sql).params(args).update(keys, "id");
        return keys.getKey().longValue();
    }

    void rename(long tenantId, Kind kind, long id, String name) {
        jdbc.sql("UPDATE consumer_" + kind.suffix
                + " SET name = ? WHERE tenant_id = ? AND id = ?")
                .params(name, tenantId, id)
                .update();
    }

    void replaceGroups(long tenantId, long id, Set<Long> groups) {
        replace(tenantId, id, "group_subject", "subject_id", "group_id", groups);
    }

    void replaceRoles(long tenantId, Kind kind, long id, Set<Long> roles) {
        replace(tenantId, id, "role_" + kind.suffix, kind.suffix + "_id", "role_id", roles);
    }

    void replacePermissions(long tenantId, Kind kind, long id, Set<String> permissions) {
        replace(tenantId,
                id,
                kind.suffix + "_permission",
                kind.suffix + "_id",
                "permission_key",
                permissions);
    }

    private void replace(
            long tenantId,
            long id,
            String table,
            String owner,
            String target,
            Iterable<?> values) {
        String delete = "DELETE FROM consumer_%s WHERE tenant_id = ? AND %s = ?"
                .formatted(table, owner);
        jdbc.sql(delete).params(tenantId, id).update();

        String insert = "INSERT INTO consumer_%s (tenant_id, %s, %s) VALUES (?, ?, ?)"
                .formatted(table, owner, target);
        for (Object value : values) {
            jdbc.sql(insert).params(tenantId, id, value).update();
        }
    }

    boolean lockTenant(long tenantId, String slug) {
        return jdbc.sql("""
                SELECT t.id FROM tenant_info t JOIN iam_namespace n ON n.id = t.namespace_id
                JOIN biz_domain b ON b.id = n.biz_id
                WHERE t.id = ? AND b.plugin_slug = ? FOR UPDATE
                """).params(tenantId, slug).query(Long.class).optional().isPresent();
    }

    void setEnabled(long tenantId, long id, boolean enabled) {
        jdbc.sql("UPDATE consumer_subject SET enabled = ? WHERE tenant_id = ? AND id = ?")
                .params(enabled, tenantId, id)
                .update();
    }

    boolean retire(long tenantId, IdentityScope scope, String key) {
        return jdbc.sql("""
                DELETE FROM consumer_subject
                WHERE tenant_id = ? AND identity_scope = ? AND subject_key = ?
                """).params(tenantId, scope.name(), key).update() == 1;
    }

    void recordChange(long tenantId, Long actorId, String operation, String detail) {
        jdbc.sql("""
                INSERT INTO consumer_change(tenant_id, actor_id, operation, detail)
                VALUES (?, ?, ?, ?)
                """).params(tenantId, actorId, operation, detail).update();
    }

    List<String> grantedPermissions(long tenantId, long id) {
        return jdbc.sql("""
                SELECT permission_key FROM consumer_subject_permission
                WHERE tenant_id = :tenantId AND subject_id = :id
                UNION
                SELECT p.permission_key FROM consumer_role_subject r
                JOIN consumer_role_permission p USING (tenant_id, role_id)
                WHERE r.tenant_id = :tenantId AND r.subject_id = :id
                UNION
                SELECT p.permission_key FROM consumer_group_subject g
                JOIN consumer_group_permission p USING (tenant_id, group_id)
                WHERE g.tenant_id = :tenantId AND g.subject_id = :id
                UNION
                SELECT p.permission_key FROM consumer_group_subject g
                JOIN consumer_role_group r USING (tenant_id, group_id)
                JOIN consumer_role_permission p
                    ON p.tenant_id = g.tenant_id AND p.role_id = r.role_id
                WHERE g.tenant_id = :tenantId AND g.subject_id = :id
                """)
                .param("tenantId", tenantId)
                .param("id", id)
                .query(String.class)
                .list();
    }
}
