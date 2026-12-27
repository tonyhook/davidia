package cc.tonyhook.davidia.core.tenant;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class AccessRepository {
    enum Kind {
        ROLE("iam_role"),
        GROUP("iam_user_group");

        final String table;

        Kind(String table) {
            this.table = table;
        }
    }

    enum Target {
        ACCOUNT("account", "user_id"),
        MEMBER("member", "member_id"),
        GROUP("group", "group_id");

        final String table;
        final String column;

        Target(String table, String column) {
            this.table = table;
            this.column = column;
        }
    }

    record Owner(long id, boolean tenant) {
        String column() {
            return tenant ? "tenant_id" : "biz_id";
        }
    }

    record Entry<T>(long id, String name, long version, Set<T> items) {
    }

    record Role(long id, String name, long version) {
    }

    private final JdbcClient jdbc;

    AccessRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Entry<String>> roles(Owner owner) {
        String sql = """
                SELECT e.id, e.name, e.version, l.permission_key AS item
                FROM iam_role e LEFT JOIN iam_role_permission l ON l.role_id = e.id
                WHERE e.%s = ? ORDER BY e.name, l.permission_key
                """.formatted(owner.column());

        return list(sql, owner.id(), String.class);
    }

    List<Entry<Long>> groups(Owner owner) {
        String sql = owner.tenant() ? """
                SELECT e.id, e.name, e.version, l.member_id AS item
                FROM iam_user_group e LEFT JOIN iam_group_member l ON l.group_id = e.id
                WHERE e.tenant_id = ? ORDER BY e.name, l.member_id
                """ : """
                SELECT e.id, e.name, e.version, l.user_id AS item
                FROM iam_user_group e LEFT JOIN iam_group_account l ON l.group_id = e.id
                WHERE e.biz_id = ? ORDER BY e.name, l.user_id
                """;

        return list(sql, owner.id(), Long.class);
    }

    private <T> List<Entry<T>> list(String sql, long ownerId, Class<T> type) {
        var rows = new LinkedHashMap<Long, Entry<T>>();
        jdbc.sql(sql).param(ownerId).query(rs -> {
            long id = rs.getLong("id");
            if (!rows.containsKey(id)) {
                rows.put(id,
                        new Entry<>(
                                id,
                                rs.getString("name"),
                                rs.getLong("version"),
                                new LinkedHashSet<>()));
            }

            T item = rs.getObject("item", type);
            if (item != null) {
                rows.get(id).items().add(item);
            }
        });

        return List.copyOf(rows.values());
    }

    long insert(Owner owner, Kind kind, String name) {
        var keys = new GeneratedKeyHolder();
        String sql = "INSERT INTO %s (%s, name) VALUES (?, ?)".formatted(kind.table,
                owner.column());

        try {
            jdbc.sql(sql).param(owner.id()).param(name).update(keys, "id");
        } catch (DuplicateKeyException duplicate) {
            throw new ResourceConflictException();
        }

        return keys.getKey().longValue();
    }

    void rename(Owner owner, Kind kind, long id, long version, String name) {
        String sql = """
                UPDATE %s SET name = ?, version = version + 1
                WHERE %s = ? AND id = ? AND version = ?
                """.formatted(kind.table, owner.column());

        try {
            int changed = jdbc.sql(sql)
                    .param(name)
                    .param(owner.id())
                    .param(id)
                    .param(version)
                    .update();
            if (changed == 0) {
                throw new StaleVersionException();
            }
        } catch (DuplicateKeyException duplicate) {
            throw new ResourceConflictException();
        }
    }

    void delete(Owner owner, Kind kind, long id, long version) {
        String sql = "DELETE FROM %s WHERE %s = ? AND id = ? AND version = ?"
                .formatted(kind.table, owner.column());

        if (jdbc.sql(sql).param(owner.id()).param(id).param(version).update() == 0) {
            throw new StaleVersionException();
        }
    }

    Set<String> permissions(long roleId) {
        return jdbc.sql("SELECT permission_key FROM iam_role_permission WHERE role_id = ?")
                .param(roleId)
                .query(String.class)
                .set();
    }

    void replacePermissions(long roleId, Set<String> keys) {
        jdbc.sql("DELETE FROM iam_role_permission WHERE role_id = ?").param(roleId).update();

        for (String key : keys) {
            jdbc.sql("""
                    INSERT INTO iam_role_permission (role_id, permission_key) VALUES (?, ?)
                    """)
                    .param(roleId)
                    .param(key)
                    .update();
        }
    }

    Set<Long> people(Owner owner, long groupId) {
        String sql = owner.tenant()
                ? "SELECT member_id FROM iam_group_member WHERE group_id = ?"
                : "SELECT user_id FROM iam_group_account WHERE group_id = ?";

        return jdbc.sql(sql).param(groupId).query(Long.class).set();
    }

    void replacePeople(Owner owner, long groupId, Set<Long> ids) {
        String clear = owner.tenant()
                ? "DELETE FROM iam_group_member WHERE group_id = ?"
                : "DELETE FROM iam_group_account WHERE group_id = ?";
        String insert = owner.tenant()
                ? "INSERT INTO iam_group_member (group_id, member_id) VALUES (?, ?)"
                : "INSERT INTO iam_group_account (group_id, user_id) VALUES (?, ?)";

        jdbc.sql(clear).param(groupId).update();
        for (long id : ids) {
            jdbc.sql(insert).param(groupId).param(id).update();
        }
    }

    List<AccessManagement.Group> groupNames(Owner owner) {
        String sql = "SELECT id, name FROM iam_user_group WHERE %s = ? ORDER BY name"
                .formatted(owner.column());

        return jdbc.sql(sql).param(owner.id()).query(AccessManagement.Group.class).list();
    }

    Role role(Owner owner, long id) {
        String sql = "SELECT id, name, version FROM iam_role WHERE %s = ? AND id = ?"
                .formatted(owner.column());

        return jdbc.sql(sql)
                .param(owner.id())
                .param(id)
                .query(Role.class)
                .optional()
                .orElseThrow(StaleVersionException::new);
    }

    void touchRole(Owner owner, long id, long version) {
        String sql = "UPDATE iam_role SET version = version + 1 WHERE %s = ? AND id = ? AND version = ?"
                .formatted(owner.column());

        if (jdbc.sql(sql).param(owner.id()).param(id).param(version).update() == 0) {
            throw new StaleVersionException();
        }
    }

    Set<Long> grants(Target target, long roleId) {
        String sql = "SELECT %s FROM iam_role_%s WHERE role_id = ? ORDER BY %s"
                .formatted(target.column, target.table, target.column);

        return jdbc.sql(sql).param(roleId).query(Long.class).set();
    }

    void replaceGrants(Target target, long roleId, Set<Long> ids) {
        String clear = "DELETE FROM iam_role_%s WHERE role_id = ?".formatted(target.table);
        String insert = "INSERT INTO iam_role_%s (role_id, %s) VALUES (?, ?)"
                .formatted(target.table, target.column);

        jdbc.sql(clear).param(roleId).update();
        for (long id : ids) {
            jdbc.sql(insert).param(roleId).param(id).update();
        }
    }

    Set<String> grantedPermissions(Owner owner, long personId) {
        Target target = owner.tenant() ? Target.MEMBER : Target.ACCOUNT;
        String sql = """
                SELECT DISTINCT p.permission_key
                FROM iam_role r
                JOIN iam_role_permission p ON p.role_id = r.id
                WHERE r.%1$s = ? AND (
                    EXISTS (SELECT 1 FROM iam_role_%2$s d
                            WHERE d.role_id = r.id AND d.%3$s = ?)
                    OR EXISTS (SELECT 1 FROM iam_role_group l
                               JOIN iam_user_group g ON g.id = l.group_id
                               JOIN iam_group_%2$s m ON m.group_id = g.id
                               WHERE l.role_id = r.id AND g.%1$s = r.%1$s AND m.%3$s = ?)
                )
                """.formatted(owner.column(), target.table, target.column);

        return jdbc.sql(sql)
                .param(owner.id())
                .param(personId)
                .param(personId)
                .query(String.class)
                .set();
    }

    Optional<String> activePlugin(AccessManagement.Actor actor) {
        var scope = actor.active();
        String sql = """
                SELECT b.plugin_slug FROM iam_user u
                JOIN iam_namespace n ON n.id = u.namespace_id
                JOIN biz_domain b ON b.id = n.biz_id
                WHERE u.id = ? AND b.id = ? AND u.enabled AND b.enabled
                """;

        if (scope == null) {
            return jdbc.sql(sql + " AND u.owner_tenant_id IS NULL")
                    .param(actor.userId())
                    .param(actor.bizId())
                    .query(String.class)
                    .optional();
        }

        return jdbc.sql(sql + """
                AND EXISTS (SELECT 1 FROM tenant_member m
                            JOIN tenant_info t ON t.id = m.tenant_id
                            WHERE t.namespace_id = n.id AND m.user_id = u.id
                              AND (u.owner_tenant_id IS NULL OR u.owner_tenant_id = t.id)
                              AND t.id = ? AND t.session_version = ? AND t.enabled
                              AND m.id = ? AND m.session_version = ? AND m.enabled)
                """)
                .param(actor.userId())
                .param(actor.bizId())
                .param(scope.tenantId())
                .param(scope.tenantVersion())
                .param(scope.memberId())
                .param(scope.memberVersion())
                .query(String.class)
                .optional();
    }
}
