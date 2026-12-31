package cc.tonyhook.davidia.core.tenant;

import cc.tonyhook.davidia.core.client.ClientDeploymentAccess;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.ConsumerAccess;
import cc.tonyhook.davidia.core.plugin.PluginAccess;
import cc.tonyhook.davidia.core.plugin.PluginCapability;
import org.springframework.stereotype.Component;

@Component
class ConsumerAccessProvider implements PluginCapability<ConsumerAccess> {
    private final WorkspaceAccess workspaces;
    private final ClientDeploymentAccess clients;
    private final ConsumerDirectories directories;
    private final ConsumerManagement consumers;

    ConsumerAccessProvider(
            WorkspaceAccess workspaces,
            ClientDeploymentAccess clients,
            ConsumerDirectories directories,
            ConsumerManagement consumers) {
        this.workspaces = workspaces;
        this.clients = clients;
        this.directories = directories;
        this.consumers = consumers;
    }

    @Override
    public Class<ConsumerAccess> type() {
        return ConsumerAccess.class;
    }

    @Override
    public ConsumerAccess bind(BusinessPlugin plugin) {
        String slug = plugin.descriptor().slug();
        return new ConsumerAccess() {
            @Override
            public void register(IdentityScope scope, Directory directory) {
                directories.register(slug, scope, directory);
            }

            @Override
            public PluginAccess.TenantMember requireAdministrator(long tenantId) {
                return workspaces.requireAdministrator(plugin, tenantId);
            }

            @Override
            public void setEnabled(long tenantId, String key, boolean enabled) {
                consumers.setEnabled(tenantId, slug, key, enabled);
            }

            @Override
            public void retire(long tenantId, String key) {
                consumers.retire(tenantId, slug, key);
            }

            @Override
            public Grants resolve(long tenantId, String key) {
                var deployment = clients.requireClientDeployment(plugin, tenantId);
                return consumers.resolve(deployment.bizId(), tenantId, slug, key);
            }
        };
    }
}
