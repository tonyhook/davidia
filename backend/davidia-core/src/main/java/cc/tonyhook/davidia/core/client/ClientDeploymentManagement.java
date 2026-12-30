package cc.tonyhook.davidia.core.client;

import java.util.Set;

import cc.tonyhook.davidia.core.plugin.ClientPlatform;

final class ClientDeploymentManagement {
    record ClientDeploymentDetails(long id, String deploymentKey, String clientSlug,
            ClientPlatform platform,
            String name, boolean enabled, boolean available, Set<Long> tenantIds, String appId,
            long version) {
    }

    record CreateClientDeployment(String clientSlug, ClientPlatform platform, String name,
            Set<Long> tenantIds, String appId, String appSecret) {
        @Override
        public String toString() {
            return "CreateClientDeployment[redacted]";
        }
    }

    record EditClientDeployment(String name, Boolean enabled, Set<Long> tenantIds,
            Long version) {
    }

    record ReplaceWechatAppSecret(String appSecret, Long version) {
        @Override
        public String toString() {
            return "ReplaceWechatAppSecret[redacted]";
        }
    }

    private ClientDeploymentManagement() {
    }
}
