package db.migration.core;

import com.addavidia.platform.core.branding.ArtworkSeed;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V3__Seed_core_artwork extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        var connection = context.getConnection();
        try (var query = connection.createStatement(); var rows = query.executeQuery("""
                SELECT e.id FROM platform_entry e
                JOIN iam_namespace n ON n.id = e.namespace_id
                WHERE n.biz_id IS NULL
                """)) {
            if (!rows.next()) {
                throw new IllegalStateException("Missing Core entry");
            }
            ArtworkSeed.insert(connection, rows.getLong("id"), "branding");
        }
    }
}
