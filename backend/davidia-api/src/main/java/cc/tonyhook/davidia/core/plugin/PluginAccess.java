package cc.tonyhook.davidia.core.plugin;

/** Request authorization for installed plugins. Permission keys are relative to the plugin. */
public interface PluginAccess {
    record BusinessUser(long bizId, long userId) {
    }

    record TenantMember(long bizId, long userId, long tenantId, long memberId) {
    }

    BusinessUser requireBusinessUser(Permission permission);

    TenantMember requireTenantMember(long tenantId);

    TenantMember requireTenantMember(long tenantId, Permission permission);
}
