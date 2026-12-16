package com.addavidia.platform.core.branding;

import java.util.Optional;

import com.addavidia.platform.core.branding.Artwork.Kind;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class BrandingRepository {
    private final JdbcClient jdbc;

    BrandingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Metadata(String digest, int length) {
    }

    Optional<Metadata> findMetadata(long entryId, Kind kind) {
        return jdbc.sql("""
                SELECT digest, content_length FROM entry_visual_asset
                WHERE entry_id = ? AND kind = ?
                """)
                .param(entryId)
                .param(kind.name())
                .query((rs, row) -> new Metadata(
                        rs.getString("digest"),
                        rs.getInt("content_length")))
                .optional();
    }

    byte[] loadContent(long entryId, Kind kind, String digest) {
        return jdbc.sql("""
                SELECT content FROM entry_visual_asset
                WHERE entry_id = ? AND kind = ? AND digest = ?
                """)
                .param(entryId)
                .param(kind.name())
                .param(digest)
                .query((rs, row) -> rs.getBytes("content"))
                .single();
    }
}
