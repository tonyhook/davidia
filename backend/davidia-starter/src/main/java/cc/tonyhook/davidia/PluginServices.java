package cc.tonyhook.davidia;

import java.util.List;
import java.util.Map;

import cc.tonyhook.davidia.core.client.ClientDeploymentAccess;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.ClientAccess;
import cc.tonyhook.davidia.core.plugin.ClientDeployment;
import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.plugin.PluginAccess;
import cc.tonyhook.davidia.core.tenant.WorkspaceAccess;

interface PluginServices {
    Map<String, Object> bind(BusinessPlugin plugin);

    record Workspace(WorkspaceAccess access, BusinessPlugin plugin) implements PluginAccess {
        @Override
        public BusinessUser requireBusinessUser(Permission permission) {
            return access.requireBusinessUser(plugin, permission);
        }

        @Override
        public TenantMember requireTenantMember(long tenantId) {
            return access.requireTenantMember(plugin, tenantId);
        }

        @Override
        public TenantMember requireTenantMember(long tenantId, Permission permission) {
            return access.requireTenantMember(plugin, tenantId, permission);
        }
    }

    record Clients(ClientDeploymentAccess access,
            BusinessPlugin plugin) implements ClientAccess {
        @Override
        public ClientDeployment requireClientDeployment() {
            return access.requireClientDeployment(plugin);
        }

        @Override
        public ClientDeployment requireClientDeployment(long tenantId) {
            return access.requireClientDeployment(plugin, tenantId);
        }

        @Override
        public List<Tenant> coveredTenants() {
            return access.coveredTenants(plugin);
        }
    }
}
