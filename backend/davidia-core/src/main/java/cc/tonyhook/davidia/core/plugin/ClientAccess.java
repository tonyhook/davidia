package cc.tonyhook.davidia.core.plugin;

import java.util.List;

public interface ClientAccess {
    record Tenant(long id, String name) {
    }

    ClientDeployment requireClientDeployment(BusinessPlugin plugin);

    ClientDeployment requireClientDeployment(BusinessPlugin plugin, long tenantId);

    List<Tenant> coveredTenants(BusinessPlugin plugin);
}
