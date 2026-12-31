package cc.tonyhook.davidia.core.plugin;

import java.util.Optional;
import java.util.Set;

/** A directory returns only subjects admitted to the requested tenant. */
public interface ConsumerAccess {
    enum IdentityScope {
        BUSINESS,
        TENANT
    }

    record Subject(String key, String display, boolean enabled) {
    }

    interface Directory {
        Optional<Subject> subject(long tenantId, String key);
    }

    record Grants(boolean active, Set<String> permissions) {
    }

    void register(IdentityScope scope, Directory directory);

    PluginAccess.TenantMember requireAdministrator(long tenantId);

    /** Deliver committed status changes in order, retrying only the latest state. */
    void setEnabled(long tenantId, String key, boolean enabled);

    /** Permanently remove this tenant’s grants after deletion. Never call on suspension. */
    void retire(long tenantId, String key);

    /** The plugin must first verify the current subject is active in this tenant. */
    Grants resolve(long tenantId, String key);
}
