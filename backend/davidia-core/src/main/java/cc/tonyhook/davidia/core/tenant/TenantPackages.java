package cc.tonyhook.davidia.core.tenant;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TenantPackages {
    record Plan(long id, String name, Set<String> permissions, Set<Long> tenantIds,
            long version) {
    }

    record EditPackage(String name, Set<String> permissions, Set<Long> tenantIds,
            Long version) {
    }

    private final JdbcClient jdbc;
    private final PluginRegistry plugins;

    TenantPackages(JdbcClient jdbc, PluginRegistry plugins) {
        this.jdbc = jdbc;
        this.plugins = plugins;
    }

    Map<String, Permission> catalog(long bizId) {
        String slug = pluginSlug(bizId);
        var catalog = new LinkedHashMap<>(plugins.catalog(slug, Permission.Scope.TENANT));
        catalog.putAll(plugins.catalog(slug, Permission.Scope.CONSUMER));
        return catalog;
    }

    Map<String, Permission> catalog(long bizId, Permission.Scope scope) {
        return plugins.catalog(pluginSlug(bizId), scope);
    }

    private String pluginSlug(long bizId) {
        return jdbc.sql("SELECT plugin_slug FROM biz_domain WHERE id = ? AND enabled")
                .param(bizId)
                .query(String.class)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public List<Plan> list(long bizId) {
        var plans = new LinkedHashMap<Long, Plan>();
        jdbc.sql("SELECT id, name, version FROM biz_package WHERE biz_id = ? ORDER BY name")
                .param(bizId)
                .query((rs, row) -> new Plan(
                        rs.getLong("id"),
                        rs.getString("name"),
                        new LinkedHashSet<>(),
                        new LinkedHashSet<>(),
                        rs.getLong("version")))
                .list()
                .forEach(plan -> plans.put(plan.id(), plan));

        if (plans.isEmpty()) {
            return List.of();
        }

        jdbc.sql("""
                SELECT package_id, permission_key FROM biz_package_permission
                WHERE package_id IN (:ids) ORDER BY permission_key
                """)
                .param("ids", plans.keySet())
                .query(rs -> {
                    plans.get(rs.getLong(1)).permissions().add(rs.getString(2));
                });
        jdbc.sql("""
                SELECT package_id, tenant_id FROM tenant_package
                WHERE package_id IN (:ids) ORDER BY tenant_id
                """)
                .param("ids", plans.keySet())
                .query(rs -> {
                    plans.get(rs.getLong(1)).tenantIds().add(rs.getLong(2));
                });

        return List.copyOf(plans.values());
    }

    @Transactional
    public Plan create(long bizId, EditPackage input) {
        String name = validate(bizId, input);
        var keys = new GeneratedKeyHolder();

        try {
            jdbc.sql("INSERT INTO biz_package(biz_id, name) VALUES (?, ?)")
                    .param(bizId)
                    .param(name)
                    .update(keys, "id");
        } catch (DuplicateKeyException duplicate) {
            throw new ResourceConflictException();
        }

        long id = keys.getKey().longValue();
        grant(bizId, id, input);
        return new Plan(id, name, input.permissions(), input.tenantIds(), 0);
    }

    @Transactional
    public Plan update(long bizId, long id, EditPackage input) {
        require(input.version() != null);

        String name = validate(bizId, input);
        try {
            int changed = jdbc.sql("""
                    UPDATE biz_package SET name = ?, version = version + 1
                    WHERE biz_id = ? AND id = ? AND version = ?
                    """)
                    .param(name)
                    .param(bizId)
                    .param(id)
                    .param(input.version())
                    .update();
            if (changed == 0) {
                throw new StaleVersionException();
            }
        } catch (DuplicateKeyException duplicate) {
            throw new ResourceConflictException();
        }

        jdbc.sql("DELETE FROM biz_package_permission WHERE package_id = ?").param(id).update();
        jdbc.sql("DELETE FROM tenant_package WHERE package_id = ?").param(id).update();
        grant(bizId, id, input);

        return new Plan(id, name, input.permissions(), input.tenantIds(), input.version() + 1);
    }

    private String validate(long bizId, EditPackage input) {
        require(input.name() != null && !input.name().isBlank()
                && input.name().strip().length() <= 128);
        require(input.permissions() != null && input.tenantIds() != null);

        var available = catalog(bizId);
        for (String key : input.permissions()) {
            require(key != null && available.containsKey(key));
        }

        return input.name().strip();
    }

    private void grant(long bizId, long id, EditPackage input) {
        for (String key : input.permissions()) {
            jdbc.sql("""
                    INSERT INTO biz_package_permission(package_id, permission_key) VALUES (?, ?)
                    """)
                    .param(id)
                    .param(key)
                    .update();
        }

        for (Long tenantId : input.tenantIds()) {
            int inserted = jdbc.sql("""
                    INSERT INTO tenant_package(tenant_id, package_id)
                    SELECT t.id, ? FROM tenant_info t
                    JOIN iam_namespace n ON n.id = t.namespace_id
                    WHERE t.id = ? AND n.biz_id = ?
                    """)
                    .param(id)
                    .param(tenantId)
                    .param(bizId)
                    .update();
            require(inserted != 0);
        }
    }

    Map<String, Permission> available(long bizId, long tenantId) {
        return available(bizId, tenantId, Permission.Scope.TENANT);
    }

    Map<String, Permission> availableForConsumers(long bizId, long tenantId) {
        return available(bizId, tenantId, Permission.Scope.CONSUMER);
    }

    private Map<String, Permission> available(
            long bizId,
            long tenantId,
            Permission.Scope scope) {
        var keys = jdbc.sql("""
                SELECT DISTINCT k.permission_key FROM tenant_package g
                JOIN biz_package p ON p.id = g.package_id
                JOIN biz_package_permission k ON k.package_id = p.id
                JOIN tenant_info t ON t.id = g.tenant_id
                JOIN iam_namespace n ON n.id = t.namespace_id AND n.biz_id = p.biz_id
                WHERE p.biz_id = ? AND t.id = ? AND t.enabled
                """)
                .param(bizId)
                .param(tenantId)
                .query(String.class)
                .set();

        var available = new LinkedHashMap<>(catalog(bizId, scope));
        available.keySet().retainAll(keys);
        return available;
    }
}
