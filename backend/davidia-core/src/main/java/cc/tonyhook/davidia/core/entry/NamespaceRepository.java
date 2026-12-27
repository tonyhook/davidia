package cc.tonyhook.davidia.core.entry;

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
        return insert(bizId, true);
    }

    public long insertAdditionalNamespace(long bizId) {
        return insert(bizId, false);
    }

    private long insert(long bizId, boolean primary) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO iam_namespace(biz_id, is_primary) VALUES (?, ?)")
                .params(bizId, primary)
                .update(keys, "id");

        return keys.getKey().longValue();
    }
}
