package com.addavidia.platform.example;

import java.util.List;

import com.addavidia.platform.core.auth.TenantScope;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class ExampleRecordRepository {
    private final JdbcClient jdbc;

    ExampleRecordRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Track(long id, String title, String artist) {
    }

    record ArtistCount(String artist, long tracks) {
    }

    List<Track> records(TenantScope scope) {
        return jdbc.sql("""
                SELECT id, title, artist FROM example_record
                WHERE biz_id = ? AND tenant_id = ? ORDER BY id DESC
                """)
                .params(scope.bizId(), scope.tenantId())
                .query(Track.class)
                .list();
    }

    Track create(TenantScope scope, String title, String artist) {
        var key = new GeneratedKeyHolder();
        jdbc.sql(
                """
                        INSERT INTO example_record (biz_id, tenant_id, title, artist) VALUES (?, ?, ?, ?)
                        """)
                .params(scope.bizId(), scope.tenantId(), title, artist)
                .update(key, "id");
        return new Track(key.getKey().longValue(), title, artist);
    }

    boolean delete(TenantScope scope, long id) {
        return jdbc
                .sql("DELETE FROM example_record WHERE biz_id = ? AND tenant_id = ? AND id = ?")
                .params(scope.bizId(), scope.tenantId(), id)
                .update() == 1;
    }

    List<ArtistCount> report(TenantScope scope) {
        return jdbc.sql("""
                SELECT artist, COUNT(*) AS tracks FROM example_record
                WHERE biz_id = ? AND tenant_id = ?
                GROUP BY artist ORDER BY tracks DESC, artist
                """)
                .params(scope.bizId(), scope.tenantId())
                .query(ArtistCount.class)
                .list();
    }
}
