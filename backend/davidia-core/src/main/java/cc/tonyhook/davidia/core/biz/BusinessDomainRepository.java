package cc.tonyhook.davidia.core.biz;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class BusinessDomainRepository {
    private final JdbcClient jdbc;

    BusinessDomainRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<BusinessDomain> findAll() {
        return jdbc.sql("""
                SELECT b.id, b.plugin_slug, b.name, e.host, b.description, b.enabled, b.version
                FROM biz_domain b JOIN iam_namespace n ON n.biz_id = b.id AND n.is_primary
                JOIN platform_entry e ON e.namespace_id = n.id
                ORDER BY b.id
                """).query(BusinessDomain.class).list();
    }

    Optional<BusinessDomain> findById(long id) {
        return jdbc.sql("""
                SELECT b.id, b.plugin_slug, b.name, e.host, b.description, b.enabled, b.version
                FROM biz_domain b JOIN iam_namespace n ON n.biz_id = b.id AND n.is_primary
                JOIN platform_entry e ON e.namespace_id = n.id
                WHERE b.id = ?
                """)
                .param(id)
                .query(BusinessDomain.class)
                .optional();
    }

    long insert(String pluginSlug, String name, String description) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO biz_domain(plugin_slug,name,description) VALUES (?,?,?)")
                .param(pluginSlug)
                .param(name)
                .param(description)
                .update(keys, "id");

        return keys.getKey().longValue();
    }

    boolean update(long id, String name, String description, boolean enabled, long version) {
        return jdbc.sql("""
                UPDATE biz_domain
                SET name = ?, description = ?,
                    session_version = session_version
                        + CASE WHEN enabled AND NOT ? THEN 1 ELSE 0 END,
                    enabled = ?, version = version + 1
                WHERE id = ? AND version = ?
                """)
                .param(name)
                .param(description)
                .param(enabled)
                .param(enabled)
                .param(id)
                .param(version)
                .update() == 1;
    }
}
