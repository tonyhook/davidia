package cc.tonyhook.davidia.core.plugin;

import java.util.List;

public interface ClientAccess {
    record Tenant(long id, String name) {
    }

    ClientDeployment requireClientDeployment();

    ClientDeployment requireClientDeployment(long tenantId);

    List<Tenant> coveredTenants();
}
