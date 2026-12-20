package db.migration.example;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.support.GeneratedKeyHolder;

public class V3__Seed_example_workspace extends BaseJavaMigration {
    @Override
    public void migrate(Context context) {
        seed(JdbcClient.create(new SingleConnectionDataSource(context.getConnection(), true)));
    }

    private void seed(JdbcClient jdbc) {
        var owner = jdbc.sql("""
                SELECT b.id AS biz_id, n.id AS namespace_id, u.id AS user_id
                FROM biz_domain b JOIN iam_namespace n ON n.biz_id = b.id AND n.is_primary
                JOIN platform_entry e ON e.namespace_id = n.id
                JOIN iam_user u ON u.namespace_id = n.id
                JOIN platform_role_grant g ON g.user_id = u.id
                WHERE b.code = 'example' AND e.host = 'example.localhost'
                  AND u.username = 'admin' AND g.role_code = 'BIZ_ADMIN'
                  AND NOT EXISTS (SELECT 1 FROM biz_plugin p
                                  WHERE p.biz_id = b.id AND p.plugin_slug = 'example')
                """).query(Owner.class).optional();
        if (owner.isEmpty()) {
            return;
        }

        var admin = owner.get();
        long bizId = admin.bizId();
        jdbc.sql("INSERT INTO biz_plugin (biz_id, plugin_slug) VALUES (?, 'example')")
                .param(bizId)
                .update();

        long basic = createPackage(jdbc, bizId, "基础包", "record:read", "record:create");
        long extra = createPackage(jdbc, bizId, "增值包", "record:delete", "report:read");
        long studio = createTenant(jdbc, admin, "湖畔工作室", basic, extra);
        long radio = createTenant(jdbc, admin, "山谷电台", basic);

        createRole(jdbc, studio, "运营", "record:read", "record:create", "record:delete");
        createRole(jdbc, studio, "分析师", "record:read", "report:read");
        createRole(jdbc, radio, "听众", "record:read");

        jdbc.sql("""
                INSERT INTO example_record (biz_id, tenant_id, title, artist) VALUES
                    (?, ?, '晨雾', '林川'), (?, ?, '橙色纸船', '洛音'), (?, ?, '潮汐', '林川'),
                    (?, ?, '山谷来信', '青石'), (?, ?, '晚风', '鹿鸣')
                """)
                .params(bizId, studio, bizId, studio, bizId, studio, bizId, radio, bizId, radio)
                .update();
    }

    private record Owner(long bizId, long namespaceId, long userId) {
    }

    private long createPackage(JdbcClient jdbc, long bizId, String name, String... keys) {
        var id = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO biz_package (biz_id, name) VALUES (?, ?)")
                .params(bizId, name)
                .update(id, "id");
        long packageId = id.getKey().longValue();
        for (String key : keys) {
            jdbc.sql(
                    "INSERT INTO biz_package_permission (package_id, permission_key) VALUES (?, ?)")
                    .params(packageId, "example:" + key)
                    .update();
        }
        return packageId;
    }

    private long createTenant(JdbcClient jdbc, Owner admin, String name, long... packages) {
        var id = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO tenant_info (namespace_id, name) VALUES (?, ?)")
                .params(admin.namespaceId(), name)
                .update(id, "id");
        long tenantId = id.getKey().longValue();
        jdbc.sql(
                "INSERT INTO tenant_member (namespace_id, tenant_id, user_id) VALUES (?, ?, ?)")
                .params(admin.namespaceId(), tenantId, admin.userId())
                .update(id, "id");
        jdbc.sql(
                "INSERT INTO tenant_platform_role_grant (member_id, role_code) VALUES (?, 'TENANT_ADMIN')")
                .param(id.getKey().longValue())
                .update();

        for (long packageId : packages) {
            jdbc.sql(
                    """
                            INSERT INTO tenant_package_grant (biz_id, namespace_id, tenant_id, package_id)
                            VALUES (?, ?, ?, ?)
                            """)
                    .params(admin.bizId(), admin.namespaceId(), tenantId, packageId)
                    .update();
        }
        return tenantId;
    }

    private void createRole(JdbcClient jdbc, long tenantId, String name, String... keys) {
        var id = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO tenant_role (tenant_id, name) VALUES (?, ?)")
                .params(tenantId, name)
                .update(id, "id");
        long roleId = id.getKey().longValue();
        for (String key : keys) {
            jdbc.sql(
                    "INSERT INTO tenant_role_permission (role_id, permission_key) VALUES (?, ?)")
                    .params(roleId, "example:" + key)
                    .update();
        }
        jdbc.sql("""
                INSERT INTO tenant_role_grant (tenant_id, member_id, role_id)
                SELECT tenant_id, id, ? FROM tenant_member WHERE tenant_id = ?
                """)
                .params(roleId, tenantId)
                .update();
    }
}
