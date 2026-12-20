-- MySQL 8+. All inputs are local to this statement.
-- Each request uses the same registered Example permission and a verified Biz session.
WITH
plugin_permission (slug, permission_key) AS (
    SELECT 'example', 'example:record:read'
),
biz_plugin (biz_id, plugin_slug, enabled) AS (
    SELECT 1, 'example', TRUE
),
iam_namespace (id, biz_id) AS (
    SELECT 12, 1
),
tenant_info (id, namespace_id, enabled) AS (
    SELECT 10, 12, TRUE UNION ALL
    SELECT 20, 12, TRUE
),
tenant_member (id, tenant_id, user_id, namespace_id, enabled) AS (
    SELECT 101, 10, 7, 12, TRUE UNION ALL
    SELECT 201, 20, 7, 12, TRUE UNION ALL
    SELECT 102, 10, 8, 12, TRUE UNION ALL
    SELECT 103, 10, 9, 12, FALSE
),
biz_package (id, biz_id) AS (
    SELECT 11, 1
),
biz_package_permission (package_id, permission_key) AS (
    SELECT 11, 'example:record:read'
),
tenant_package_grant (biz_id, tenant_id, package_id, namespace_id) AS (
    SELECT 1, 10, 11, 12
),
tenant_role (id, tenant_id, name) AS (
    SELECT 31, 10, 'READER' UNION ALL
    SELECT 32, 20, 'READER'
),
tenant_platform_role_grant (member_id, role_code) AS (
    SELECT 102, 'TENANT_ADMIN'
),
tenant_role_permission (role_id, permission_key) AS (
    SELECT 31, 'example:record:read' UNION ALL
    SELECT 32, 'example:record:read'
),
tenant_role_grant (tenant_id, member_id, role_id) AS (
    SELECT 10, 101, 31 UNION ALL
    SELECT 20, 201, 32 UNION ALL
    SELECT 10, 103, 31
),
example_record (id, biz_id, tenant_id) AS (
    SELECT 501, 1, 10 UNION ALL
    SELECT 502, 1, 20
),
requests (scenario, biz_id, tenant_id, user_id, expected_record) AS (
    SELECT 'reader in A',      1, 10, 7, 501 UNION ALL
    SELECT 'no package in B',  1, 20, 7, NULL UNION ALL
    SELECT 'admin only',       1, 10, 8, NULL UNION ALL
    SELECT 'inactive member',  1, 10, 9, NULL UNION ALL
    SELECT 'not a member',     1, 10, 6, NULL UNION ALL
    SELECT 'wrong domain',     2, 10, 7, NULL
),
effective AS (
    SELECT DISTINCT n.biz_id, t.id AS tenant_id, m.user_id, p.permission_key
    FROM tenant_info t
    JOIN iam_namespace n ON n.id = t.namespace_id
    JOIN tenant_member m ON m.tenant_id = t.id AND m.enabled
    JOIN tenant_role_grant mr ON mr.tenant_id = t.id AND mr.member_id = m.id
    JOIN tenant_role r ON r.id = mr.role_id AND r.tenant_id = t.id
    JOIN tenant_role_permission rp ON rp.role_id = r.id
    JOIN tenant_package_grant s ON s.biz_id = n.biz_id AND s.tenant_id = t.id
    JOIN biz_package b ON b.id = s.package_id AND b.biz_id = n.biz_id
    JOIN biz_package_permission bp ON bp.package_id = b.id AND bp.permission_key = rp.permission_key
    JOIN plugin_permission p ON p.permission_key = bp.permission_key
    JOIN biz_plugin a ON a.biz_id = n.biz_id AND a.plugin_slug = p.slug AND a.enabled
    WHERE t.enabled
)
SELECT q.scenario, e.permission_key, x.id AS visible_record,
       (x.id <=> q.expected_record)
           AND ((e.permission_key IS NOT NULL) = (q.expected_record IS NOT NULL)) AS passed
FROM requests q
LEFT JOIN effective e ON e.biz_id = q.biz_id AND e.tenant_id = q.tenant_id
    AND e.user_id = q.user_id AND e.permission_key = 'example:record:read'
LEFT JOIN example_record x ON x.biz_id = e.biz_id AND x.tenant_id = e.tenant_id
ORDER BY q.scenario;
