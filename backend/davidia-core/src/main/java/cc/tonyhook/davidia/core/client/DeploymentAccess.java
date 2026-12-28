package cc.tonyhook.davidia.core.client;

import java.util.List;

import cc.tonyhook.davidia.core.entry.EntryResolver;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.ClientAccess;
import cc.tonyhook.davidia.core.plugin.ClientDeployment;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
class DeploymentAccess implements ClientAccess {
    private static final String DEPLOYMENT = DeploymentAccess.class.getName();
    private static final String KEY_HEADER = "X-Deployment-Key";
    private static final int DEPLOYMENT_KEY_LENGTH = 36;

    private final HttpServletRequest request;
    private final JdbcClient jdbc;
    private final PluginRegistry plugins;

    DeploymentAccess(HttpServletRequest request, JdbcClient jdbc, PluginRegistry plugins) {
        this.request = request;
        this.jdbc = jdbc;
        this.plugins = plugins;
    }

    boolean admit(HttpServletRequest incoming, String slug) {
        incoming.removeAttribute(DEPLOYMENT);
        var keys = incoming.getHeaders(KEY_HEADER);
        if (slug == null || !plugins.installed().containsKey(slug) || !keys.hasMoreElements()) {
            return false;
        }

        String key = keys.nextElement();
        if (keys.hasMoreElements() || key.length() != DEPLOYMENT_KEY_LENGTH) {
            return false;
        }

        var deployment = jdbc.sql("""
                SELECT d.id, d.biz_id, d.client_slug, d.platform
                FROM client_entry e JOIN biz_domain b ON b.id = e.biz_id
                JOIN client_deployment d ON d.biz_id = b.id
                WHERE e.host = ? AND b.plugin_slug = ? AND d.deployment_key = ?
                  AND e.enabled AND b.enabled AND d.enabled
                """)
                .params(EntryResolver.normalize(incoming.getServerName()), slug, key)
                .query(ClientDeployment.class)
                .optional()
                .orElse(null);
        if (deployment == null) {
            return false;
        }

        var client = plugins.clients(slug).get(deployment.clientSlug());
        if (client == null || !client.platforms().contains(deployment.platform())) {
            return false;
        }

        incoming.setAttribute(DEPLOYMENT, new Resolved(slug, deployment));
        return true;
    }

    @Override
    public ClientDeployment requireClientDeployment(BusinessPlugin plugin) {
        if (request.getAttribute(DEPLOYMENT) instanceof Resolved resolved
                && resolved.slug().equals(plugin.descriptor().slug())) {
            return resolved.deployment();
        }
        throw new AccessDeniedException("Client deployment required");
    }

    @Override
    public ClientDeployment requireClientDeployment(BusinessPlugin plugin, long tenantId) {
        var deployment = requireClientDeployment(plugin);
        return jdbc.sql("""
                SELECT t.id FROM client_deployment_tenant c
                JOIN tenant_info t ON t.id = c.tenant_id
                JOIN iam_namespace n ON n.id = t.namespace_id
                WHERE c.deployment_id = ? AND t.id = ? AND n.biz_id = ? AND t.enabled
                """)
                .params(deployment.id(), tenantId, deployment.bizId())
                .query(Long.class)
                .optional()
                .map(ignored -> deployment)
                .orElseThrow(
                        () -> new AccessDeniedException("Tenant outside deployment coverage"));
    }

    @Override
    public List<Tenant> coveredTenants(BusinessPlugin plugin) {
        var deployment = requireClientDeployment(plugin);
        return jdbc.sql("""
                SELECT t.id, t.name FROM client_deployment_tenant c
                JOIN tenant_info t ON t.id = c.tenant_id
                JOIN iam_namespace n ON n.id = t.namespace_id
                WHERE c.deployment_id = ? AND n.biz_id = ? AND t.enabled
                ORDER BY t.name, t.id
                """).params(deployment.id(), deployment.bizId()).query(Tenant.class).list();
    }

    boolean isCurrent(ClientDeployment deployment) {
        return request.getAttribute(DEPLOYMENT) instanceof Resolved resolved
                && resolved.deployment().equals(deployment);
    }

    private record Resolved(String slug, ClientDeployment deployment) {
    }
}
