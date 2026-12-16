package com.addavidia.platform.core.branding;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

public final class ArtworkSeed {
    private ArtworkSeed() {
    }

    public static void insert(Connection connection, long entryId, String directory)
            throws IOException, SQLException {
        var assets = Artwork.bundled(directory);
        try (var insert = connection.prepareStatement("""
                INSERT INTO entry_visual_asset(entry_id, kind, digest, content_length, content)
                VALUES (?,?,?,?,?)
                """)) {
            for (var entry : assets.entrySet()) {
                var asset = entry.getValue();
                insert.setLong(1, entryId);
                insert.setString(2, entry.getKey().name());
                insert.setString(3, asset.digest());
                insert.setInt(4, asset.bytes().length);
                insert.setBytes(5, asset.bytes());
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }
}
