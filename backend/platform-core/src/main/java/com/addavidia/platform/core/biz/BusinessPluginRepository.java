package com.addavidia.platform.core.biz;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BusinessPluginRepository {
    private final JdbcClient jdbc;

    BusinessPluginRepository(JdbcClient jdbc) {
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
}
