package cc.tonyhook.davidia.core.plugin;

/** Request authorization for installed plugins. Permission keys are relative to the plugin. */
public interface PluginAccess {
    record BusinessUser(long bizId, long userId) {
    }

    record TenantMember(long bizId, long userId, long tenantId, long memberId) {
    }

    BusinessUser requireBusinessUser(BusinessPlugin plugin, Permission permission);

    TenantMember requireTenantMember(BusinessPlugin plugin, long tenantId);

    TenantMember requireTenantMember(
            BusinessPlugin plugin,
            long tenantId,
            Permission permission);
}
