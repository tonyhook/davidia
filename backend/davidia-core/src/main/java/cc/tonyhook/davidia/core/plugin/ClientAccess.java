package cc.tonyhook.davidia.core.plugin;

public interface ClientAccess {
    ClientDeployment requireClientDeployment(BusinessPlugin plugin);

    ClientDeployment requireClientDeployment(BusinessPlugin plugin, long tenantId);
}
