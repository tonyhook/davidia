package cc.tonyhook.davidia.core.tenant;

final class TenantManagement {
    private TenantManagement() {
    }

    record Tenant(long id, String name, boolean enabled, long namespaceId, String host,
            long version, long activeAdministrators) {
    }

    record TenantEntry(long namespaceId, String host, boolean primaryEntry) {
    }

    record CreateEntry(String host) {
    }

    record EditEntry(String host, String previousHost) {
    }

    record Candidate(long id, String username) {
    }

    record CreateTenant(String name, Long namespaceId, String username, String password,
            Long administratorId) {
        @Override
        public String toString() {
            return "CreateTenant[namespaceId=" + namespaceId + "]";
        }
    }

    record EditTenant(String name, Boolean enabled, Long version) {
    }

    record AppointAdministrator(Long administratorId, String username, String password) {
        @Override
        public String toString() {
            return "AppointAdministrator[administratorId=" + administratorId + "]";
        }
    }
}
