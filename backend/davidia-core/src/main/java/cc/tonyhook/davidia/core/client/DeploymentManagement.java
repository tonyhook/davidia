package cc.tonyhook.davidia.core.client;

import java.util.Set;

import cc.tonyhook.davidia.core.plugin.ClientPlatform;

final class DeploymentManagement {
    record Deployment(long id, String deploymentKey, String clientSlug, ClientPlatform platform,
            String name, boolean enabled, boolean available, Set<Long> tenantIds, String appId,
            long version) {
    }

    record CreateDeployment(String clientSlug, ClientPlatform platform, String name,
            Set<Long> tenantIds, String appId, String appSecret) {
        @Override
        public String toString() {
            return "CreateDeployment[redacted]";
        }
    }

    record EditDeployment(String name, Boolean enabled, Set<Long> tenantIds, Long version) {
    }

    record ReplaceSecret(String appSecret, Long version) {
        @Override
        public String toString() {
            return "ReplaceSecret[redacted]";
        }
    }

    private DeploymentManagement() {
    }
}
