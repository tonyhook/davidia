package com.addavidia.platform.core.entry;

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
}
