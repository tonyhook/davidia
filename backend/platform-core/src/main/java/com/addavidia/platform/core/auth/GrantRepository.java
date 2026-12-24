package com.addavidia.platform.core.auth;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.addavidia.platform.core.error.StaleVersionException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class GrantRepository {
    private final JdbcClient jdbc;

    GrantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Scope(long bizId, Long tenantId) {
        boolean role() {
            return tenantId != null;
        }

        long owner() {
            return role() ? tenantId : bizId;
        }
    }

    record Target(long id, String name, boolean enabled) {
    }

    record Definition(long id, String name, long version, Set<String> permissions,
            Set<Long> targets) {
    }

    private record Name(long id, String name, long version) {
    }

    List<Target> targets(Scope scope) {
        return jdbc.sql(scope.role() ? """
                SELECT m.id, u.username AS name, (m.enabled AND u.enabled) AS enabled
                FROM tenant_member m
                JOIN iam_user u ON u.id = m.user_id
                WHERE m.tenant_id = ?
                ORDER BY m.id
                """ : """
                SELECT t.id, t.name, t.enabled
                FROM tenant_info t
                JOIN iam_namespace n ON n.id = t.namespace_id
                WHERE n.biz_id = ?
                ORDER BY t.id
                """)
                .param(scope.owner())
                .query(Target.class)
                .list();
    }

    Set<String> entitlements(Scope scope) {
        return jdbc.sql("""
                SELECT DISTINCT p.permission_key
                FROM tenant_package_grant g
                JOIN biz_package_permission p ON p.package_id = g.package_id
                WHERE g.biz_id = ? AND g.tenant_id = ?
                """)
                .param(scope.bizId())
                .param(scope.tenantId())
                .query(String.class)
                .set();
    }

    List<Definition> definitions(Scope scope) {
        var names = jdbc
                .sql(scope.role()
                        ? "SELECT id, name, version FROM tenant_role WHERE tenant_id = ? ORDER BY id"
                        : "SELECT id, name, version FROM biz_package WHERE biz_id = ? ORDER BY id")
                .param(scope.owner())
                .query(Name.class)
                .list();

        var permissions = new HashMap<Long, Set<String>>();
        jdbc.sql(scope.role() ? """
                SELECT d.id, p.permission_key
                FROM tenant_role d
                JOIN tenant_role_permission p ON p.role_id = d.id
                WHERE d.tenant_id = ?
                """ : """
                SELECT d.id, p.permission_key
                FROM biz_package d
                JOIN biz_package_permission p ON p.package_id = d.id
                WHERE d.biz_id = ?
                """)
                .param(scope.owner())
                .query(rs -> {
                    permissions.computeIfAbsent(rs.getLong(1), ignored -> new HashSet<>())
                            .add(rs.getString(2));
                });

        var targets = new HashMap<Long, Set<Long>>();
        jdbc.sql(scope.role()
                ? "SELECT role_id, member_id FROM tenant_role_grant WHERE tenant_id = ?"
                : "SELECT package_id, tenant_id FROM tenant_package_grant WHERE biz_id = ?")
                .param(scope.owner())
                .query(rs -> {
                    targets.computeIfAbsent(rs.getLong(1), ignored -> new HashSet<>())
                            .add(rs.getLong(2));
                });

        return names.stream()
                .map(n -> new Definition(
                        n.id(),
                        n.name(),
                        n.version(),
                        permissions.getOrDefault(n.id(), Set.of()),
                        targets.getOrDefault(n.id(), Set.of())))
                .toList();
    }

    long save(
            Scope scope,
            Long id,
            String name,
            long version,
            Set<String> permissions,
            Set<Long> targets) {
        if (id == null) {
            var keys = new GeneratedKeyHolder();
            jdbc.sql(scope.role()
                    ? "INSERT INTO tenant_role(tenant_id, name) VALUES (?, ?)"
                    : "INSERT INTO biz_package(biz_id, name) VALUES (?, ?)")
                    .param(scope.owner())
                    .param(name)
                    .update(keys, "id");
            id = keys.getKey().longValue();
        } else {
            int updated = jdbc.sql(scope.role() ? """
                    UPDATE tenant_role SET name = ?, version = version + 1
                    WHERE tenant_id = ? AND id = ? AND version = ?
                    """ : """
                    UPDATE biz_package SET name = ?, version = version + 1
                    WHERE biz_id = ? AND id = ? AND version = ?
                    """)
                    .param(name)
                    .param(scope.owner())
                    .param(id)
                    .param(version)
                    .update();
            if (updated == 0) {
                throw new StaleVersionException();
            }
            jdbc.sql(scope.role()
                    ? "DELETE FROM tenant_role_permission WHERE role_id = ?"
                    : "DELETE FROM biz_package_permission WHERE package_id = ?")
                    .param(id)
                    .update();
            jdbc.sql(scope.role()
                    ? "DELETE FROM tenant_role_grant WHERE role_id = ?"
                    : "DELETE FROM tenant_package_grant WHERE package_id = ?")
                    .param(id)
                    .update();
        }

        for (String key : permissions) {
            jdbc.sql(scope.role() ? """
                    INSERT INTO tenant_role_permission(role_id, permission_key)
                    VALUES (?, ?)
                    """ : """
                    INSERT INTO biz_package_permission(package_id, permission_key)
                    VALUES (?, ?)
                    """)
                    .param(id)
                    .param(key)
                    .update();
        }

        for (long target : targets) {
            if (scope.role()) {
                jdbc.sql("""
                        INSERT INTO tenant_role_grant(tenant_id, member_id, role_id)
                        VALUES (?, ?, ?)
                        """)
                        .param(scope.tenantId())
                        .param(target)
                        .param(id)
                        .update();
            } else {
                jdbc.sql("""
                        INSERT INTO tenant_package_grant(biz_id, tenant_id,
                            package_id, namespace_id)
                        SELECT n.biz_id, t.id, ?, t.namespace_id
                        FROM tenant_info t
                        JOIN iam_namespace n ON n.id = t.namespace_id
                        WHERE n.biz_id = ? AND t.id = ?
                        """)
                        .param(id)
                        .param(scope.bizId())
                        .param(target)
                        .update();
            }
        }
        return id;
    }
}
