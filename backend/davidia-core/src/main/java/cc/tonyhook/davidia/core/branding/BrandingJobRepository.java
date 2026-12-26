package cc.tonyhook.davidia.core.branding;

import java.util.Optional;

import cc.tonyhook.davidia.core.branding.Artwork.Kind;
import cc.tonyhook.davidia.core.branding.BrandingJob.Preview;
import cc.tonyhook.davidia.core.branding.BrandingJob.State;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class BrandingJobRepository {
    record Domain(long entryId, boolean enabled, String description) {
    }

    private final JdbcClient jdbc;

    BrandingJobRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Domain> findDomain(long id) {
        return jdbc.sql("""
                SELECT e.id AS entry_id, b.enabled, b.description
                FROM biz_domain b
                JOIN iam_namespace n ON n.biz_id = b.id AND n.is_primary
                JOIN platform_entry e ON e.namespace_id = n.id
                WHERE b.id = ?
                """)
                .param(id)
                .query(Domain.class)
                .optional();
    }

    Optional<Domain> lockDomain(long id) {
        return jdbc.sql("""
                SELECT e.id AS entry_id, b.enabled, b.description
                FROM biz_domain b
                JOIN iam_namespace n ON n.biz_id = b.id AND n.is_primary
                JOIN platform_entry e ON e.namespace_id = n.id
                WHERE b.id = ?
                FOR UPDATE
                """)
                .param(id)
                .query(Domain.class)
                .optional();
    }

    Optional<Preview> preview(long bizId) {
        return jdbc.sql("""
                SELECT image.content AS illustration, icon.content AS icon
                FROM entry_visual_asset image
                JOIN entry_visual_asset icon ON image.entry_id = icon.entry_id
                JOIN platform_entry e ON e.id = image.entry_id
                JOIN iam_namespace n ON n.id = e.namespace_id
                WHERE n.biz_id = ? AND n.is_primary AND image.kind = ? AND icon.kind = ?
                """)
                .param(bizId)
                .param(Kind.LOGIN.name())
                .param(Kind.SMALL.name())
                .query(Preview.class)
                .optional();
    }

    boolean hasAssets(long entryId) {
        return jdbc.sql("SELECT COUNT(*) FROM entry_visual_asset WHERE entry_id = ?")
                .param(entryId)
                .query(Integer.class)
                .single() > 0;
    }

    Optional<BrandingJob> findJob(long id) {
        return jdbc.sql("SELECT state, started_at FROM biz_visual_job WHERE biz_id = ?")
                .param(id)
                .query(BrandingJob.class)
                .optional();
    }

    void insertJob(long id, String token, long startedAt) {
        jdbc.sql("INSERT INTO biz_visual_job(claim,state,started_at,biz_id) VALUES (?,?,?,?)")
                .param(token)
                .param(State.RUNNING.name())
                .param(startedAt)
                .param(id)
                .update();
    }

    void restartJob(long id, String token, long startedAt) {
        jdbc.sql("UPDATE biz_visual_job SET claim=?,state=?,started_at=? WHERE biz_id=?")
                .param(token)
                .param(State.RUNNING.name())
                .param(startedAt)
                .param(id)
                .update();
    }

    boolean finish(long id, String token, State state) {
        return jdbc.sql("""
                UPDATE biz_visual_job SET state=? WHERE biz_id=? AND claim=? AND state=?
                """)
                .param(state.name())
                .param(id)
                .param(token)
                .param(State.RUNNING.name())
                .update() == 1;
    }

    void insertAsset(long entryId, Kind kind, Artwork.Asset asset) {
        jdbc.sql("""
                INSERT INTO entry_visual_asset(entry_id,kind,digest,content_length,content)
                VALUES (?,?,?,?,?)
                """)
                .param(entryId)
                .param(kind.name())
                .param(asset.digest())
                .param(asset.bytes().length)
                .param(asset.bytes())
                .update();
    }
}
