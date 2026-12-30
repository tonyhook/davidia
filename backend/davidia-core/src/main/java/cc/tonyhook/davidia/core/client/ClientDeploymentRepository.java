package cc.tonyhook.davidia.core.client;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.CreateClientDeployment;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.ClientDeploymentDetails;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.EditClientDeployment;
import cc.tonyhook.davidia.core.crypto.SecretCipher;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.plugin.Client;
import cc.tonyhook.davidia.core.plugin.ClientPlatform;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class ClientDeploymentRepository {
    private final JdbcClient jdbc;
    private final PluginRegistry plugins;
    private final SecretCipher cipher;

    ClientDeploymentRepository(JdbcClient jdbc, PluginRegistry plugins, SecretCipher cipher) {
        this.jdbc = jdbc;
        this.plugins = plugins;
        this.cipher = cipher;
    }

    Map<String, Client> clients(long bizId) {
        String slug = jdbc.sql("SELECT plugin_slug FROM biz_domain WHERE id = ? AND enabled")
                .param(bizId)
                .query(String.class)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
        return plugins.clients(slug);
    }

    List<ClientDeploymentDetails> findAll(long bizId) {
        return find(bizId, null);
    }

    ClientDeploymentDetails get(long bizId, long id) {
        return find(bizId, id).stream().findFirst().orElseThrow(ResourceNotFoundException::new);
    }

    private List<ClientDeploymentDetails> find(long bizId, Long id) {
        var clients = clients(bizId);
        var deployments = new LinkedHashMap<Long, ClientDeploymentDetails>();
        jdbc.sql("""
                SELECT d.id, d.deployment_key, d.client_slug, d.platform, d.name, d.enabled,
                       d.version, w.app_id
                FROM client_deployment d LEFT JOIN wechat_credential w ON w.deployment_id = d.id
                WHERE d.biz_id = :biz AND (:id IS NULL OR d.id = :id) ORDER BY d.name, d.id
                """).param("biz", bizId).param("id", id).query((rs, row) -> {
            String slug = rs.getString("client_slug");
            var platform = ClientPlatform.valueOf(rs.getString("platform"));
            Client client = clients.get(slug);
            return new ClientDeploymentDetails(
                    rs.getLong("id"),
                    rs.getString("deployment_key"),
                    slug,
                    platform,
                    rs.getString("name"),
                    rs.getBoolean("enabled"),
                    client != null && client.platforms().contains(platform),
                    new LinkedHashSet<>(),
                    rs.getString("app_id"),
                    rs.getLong("version"));
        }).list().forEach(d -> deployments.put(d.id(), d));

        jdbc.sql("""
                SELECT c.deployment_id, c.tenant_id FROM client_deployment_tenant c
                JOIN client_deployment d ON d.id = c.deployment_id
                WHERE d.biz_id = :biz AND (:id IS NULL OR d.id = :id) ORDER BY c.tenant_id
                """).param("biz", bizId).param("id", id).query(rs -> {
            deployments.get(rs.getLong("deployment_id"))
                    .tenantIds()
                    .add(rs.getLong("tenant_id"));
        });

        return List.copyOf(deployments.values());
    }

    long insert(long bizId, CreateClientDeployment input) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO client_deployment
                    (biz_id, deployment_key, client_slug, platform, name)
                VALUES (?, ?, ?, ?, ?)
                """)
                .params(bizId,
                        UUID.randomUUID().toString(),
                        input.clientSlug(),
                        input.platform().name(),
                        input.name().strip())
                .update(keys, "id");
        long id = keys.getKey().longValue();

        insertCoverage(bizId, id, input.tenantIds());
        if (input.appId() != null) {
            byte[] secret = cipher.encrypt(wechatSecretContext(id, input.appId()),
                    input.appSecret());
            jdbc.sql("""
                    INSERT INTO wechat_credential (deployment_id, app_id, app_secret)
                    VALUES (?, ?, ?)
                    """)
                    .params(id, input.appId(), secret)
                    .update();
        }

        return id;
    }

    void update(long bizId, long id, EditClientDeployment input) {
        int updated = jdbc.sql("""
                UPDATE client_deployment SET name = ?, enabled = ?, version = version + 1
                WHERE biz_id = ? AND id = ? AND version = ?
                """)
                .params(input.name().strip(), input.enabled(), bizId, id, input.version())
                .update();
        checkVersion(bizId, id, updated);

        jdbc.sql("DELETE FROM client_deployment_tenant WHERE deployment_id = ?")
                .param(id)
                .update();
        insertCoverage(bizId, id, input.tenantIds());
    }

    String wechatAppId(long bizId, long id) {
        return jdbc.sql("""
                SELECT w.app_id FROM wechat_credential w
                JOIN client_deployment d ON d.id = w.deployment_id
                WHERE d.biz_id = ? AND d.id = ?
                """)
                .params(bizId, id)
                .query(String.class)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    void replaceWechatAppSecret(
            long bizId,
            long id,
            long version,
            String appId,
            String appSecret) {
        int updated = jdbc.sql("""
                UPDATE client_deployment SET version = version + 1
                WHERE biz_id = ? AND id = ? AND version = ?
                """).params(bizId, id, version).update();
        checkVersion(bizId, id, updated);

        if (jdbc.sql("""
                UPDATE wechat_credential SET app_secret = ?
                WHERE deployment_id = ? AND app_id = ?
                """)
                .params(cipher.encrypt(wechatSecretContext(id, appId), appSecret), id, appId)
                .update() != 1) {
            throw new ResourceNotFoundException();
        }
    }

    private void insertCoverage(long bizId, long id, Set<Long> tenantIds) {
        int inserted = jdbc.sql("""
                INSERT INTO client_deployment_tenant (deployment_id, tenant_id)
                SELECT :id, t.id FROM tenant_info t
                JOIN iam_namespace n ON n.id = t.namespace_id
                WHERE n.biz_id = :biz AND t.id IN (:tenantIds)
                """).param("id", id).param("biz", bizId).param("tenantIds", tenantIds).update();
        require(inserted == tenantIds.size());
    }

    private void checkVersion(long bizId, long id, int updated) {
        if (updated == 0) {
            if (jdbc.sql("SELECT id FROM client_deployment WHERE biz_id = ? AND id = ?")
                    .params(bizId, id)
                    .query(Long.class)
                    .optional()
                    .isEmpty()) {
                throw new ResourceNotFoundException();
            }
            throw new StaleVersionException();
        }
    }

    static String wechatSecretContext(long id, String appId) {
        return "wechat:" + id + ":" + appId;
    }
}
