package cc.tonyhook.davidia.core.biz;

public record BusinessDomain(long id, String pluginSlug, String name, String host,
        String description, boolean enabled, long version) {

    public record CreateBusinessDomain(String pluginSlug, String name, String host,
            String description, String username, String password) {
        @Override
        public String toString() {
            return "CreateBusinessDomain[pluginSlug=" + pluginSlug + "]";
        }
    }

    public record EditBusinessDomain(String name, String host, String description,
            Boolean enabled, Long version) {
    }
}
