package com.addavidia.platform.core.auth;

final class TenantManagement {
    private TenantManagement() {
    }

    record Tenant(long id, String name, boolean enabled, long namespaceId, String host,
            long version) {
    }

    record TenantEntry(long namespaceId, String host, boolean primaryEntry) {
    }

    record CreateTenant(String name, Long namespaceId, String username, String password,
            Long administratorId) {
        CreateTenant(String name, Long namespaceId, String username, String password) {
            this(name, namespaceId, username, password, null);
        }

        @Override
        public String toString() {
            return "CreateTenant[namespaceId=" + namespaceId + "]";
        }
    }

    record EditTenant(String name, Boolean enabled, Long version) {
    }
}
