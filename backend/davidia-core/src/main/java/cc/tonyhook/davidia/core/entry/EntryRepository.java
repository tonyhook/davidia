package cc.tonyhook.davidia.core.entry;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class EntryRepository {
    private final JdbcClient jdbc;

    public EntryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Entry.Core> findCore(String host) {
        return jdbc.sql("""
                SELECT e.id, e.namespace_id FROM platform_entry e
                JOIN iam_namespace n ON n.id = e.namespace_id
                WHERE n.biz_id IS NULL AND e.host IS NULL
                """)
                .query((rs, row) -> new Entry.Core(
                        rs.getLong("id"),
                        host,
                        rs.getLong("namespace_id")))
                .optional();
    }

    Optional<Entry.Business> findEnabledBusiness(String host) {
        return jdbc.sql("""
                SELECT e.id, e.namespace_id, n.biz_id, b.plugin_slug, b.name
                FROM platform_entry e
                JOIN iam_namespace n ON n.id = e.namespace_id
                JOIN biz_domain b ON b.id = n.biz_id
                WHERE b.enabled AND e.host = ?
                """)
                .param(host)
                .query((rs, row) -> new Entry.Business(
                        rs.getLong("id"),
                        host,
                        rs.getLong("namespace_id"),
                        rs.getLong("biz_id"),
                        rs.getString("plugin_slug"),
                        rs.getString("name")))
                .optional();
    }

    public long insertEntry(long namespaceId, String host) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO platform_entry(namespace_id, host) VALUES (?,?)")
                .param(namespaceId)
                .param(host)
                .update(keys, "id");

        return keys.getKey().longValue();
    }

    public Optional<String> lockAdditionalHost(long bizId, long namespaceId) {
        return jdbc.sql("""
                SELECT e.host FROM platform_entry e
                JOIN iam_namespace n ON n.id = e.namespace_id
                WHERE n.biz_id = ? AND n.id = ? AND NOT n.is_primary
                FOR UPDATE
                """).params(bizId, namespaceId).query(String.class).optional();
    }

    public void updateAdditionalHost(long bizId, long namespaceId, String host) {
        jdbc.sql("""
                UPDATE platform_entry SET host = ?
                WHERE namespace_id = (
                    SELECT id FROM iam_namespace WHERE biz_id = ? AND id = ? AND NOT is_primary
                )
                """).params(host, bizId, namespaceId).update();
    }

    public void updateHost(long bizId, String host) {
        jdbc.sql(
                """
                        UPDATE platform_entry SET host = ?
                        WHERE namespace_id = (SELECT id FROM iam_namespace WHERE biz_id = ? AND is_primary)
                          AND host <> ?
                        """)
                .param(host)
                .param(bizId)
                .param(host)
                .update();
    }
}
