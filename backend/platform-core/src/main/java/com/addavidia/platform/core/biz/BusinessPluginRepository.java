package com.addavidia.platform.core.biz;

import java.util.List;

import com.addavidia.platform.core.error.StaleVersionException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BusinessPluginRepository {
    private final JdbcClient jdbc;

    public BusinessPluginRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> enabledSlugs(long bizId) {
        return jdbc.sql("""
                SELECT plugin_slug
                FROM biz_plugin
                WHERE biz_id = ? AND enabled = TRUE
                ORDER BY display_order, plugin_slug
                """)
                .param(bizId)
                .query(String.class)
                .list();
    }

    public record Binding(String pluginSlug, boolean enabled, int displayOrder, Long version) {
    }

    public List<Binding> list(long bizId) {
        return jdbc.sql("""
                SELECT plugin_slug, enabled, display_order, version
                FROM biz_plugin
                WHERE biz_id = ? ORDER BY display_order, plugin_slug
                """)
                .param(bizId)
                .query(Binding.class)
                .list();
    }

    public Binding save(long bizId, Binding input) {
        if (input.version() == null) {
            try {
                jdbc.sql("""
                        INSERT INTO biz_plugin(biz_id, plugin_slug, enabled, display_order)
                        VALUES (?, ?, ?, ?)
                        """)
                        .param(bizId)
                        .param(input.pluginSlug())
                        .param(input.enabled())
                        .param(input.displayOrder())
                        .update();
            } catch (DuplicateKeyException e) {
                throw new StaleVersionException();
            }
            return new Binding(input.pluginSlug(), input.enabled(), input.displayOrder(), 0L);
        }

        int updated = jdbc.sql("""
                UPDATE biz_plugin
                SET enabled = ?, display_order = ?, version = version + 1
                WHERE biz_id = ? AND plugin_slug = ? AND version = ?
                """)
                .param(input.enabled())
                .param(input.displayOrder())
                .param(bizId)
                .param(input.pluginSlug())
                .param(input.version())
                .update();
        if (updated == 0) {
            throw new StaleVersionException();
        }
        return new Binding(
                input.pluginSlug(),
                input.enabled(),
                input.displayOrder(),
                input.version() + 1);
    }
}
