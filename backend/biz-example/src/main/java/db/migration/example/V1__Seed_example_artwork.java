package db.migration.example;

import java.sql.Statement;

import com.addavidia.platform.core.biz.BusinessBootstrap;
import com.addavidia.platform.core.branding.ArtworkSeed;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V1__Seed_example_artwork extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        var connection = context.getConnection();
        try (var query = connection.createStatement(); var rows = query.executeQuery("""
                SELECT 1 FROM biz_domain WHERE code='example'
                UNION ALL SELECT 1 FROM platform_entry WHERE host='example.localhost'
                """)) {
            if (rows.next()) {
                return;
            }
        }
        long id;
        try (var create = connection.prepareStatement("""
                INSERT INTO biz_domain(code,name,description)
                VALUES ('example','Example','示例业务，湖面上的橙色折纸帆船')
                """, Statement.RETURN_GENERATED_KEYS)) {
            create.executeUpdate();
            try (var keys = create.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new IllegalStateException("Missing example domain id");
                }
                id = keys.getLong(1);
            }
        }
        long entryId = BusinessBootstrap.insert(connection, id, "example.localhost");
        ArtworkSeed.insert(connection, entryId, "branding/example");
    }
}
