package cc.tonyhook.davidia.core.plugin;

/** A relative resource:action key. The platform supplies the namespace. */
public record Permission(Scope scope, String key, String en,
        String zh) {
    public enum Scope {
        BUSINESS,
        TENANT,
        CONSUMER
    }

    public Permission {
        if (scope == null) {
            throw new IllegalArgumentException("Permission scope required");
        }

        if (en == null || en.isBlank() || zh == null || zh.isBlank()) {
            throw new IllegalArgumentException("Permission labels required");
        }
    }

    public String qualifiedKey(String pluginSlug) {
        return pluginSlug + (scope == Scope.CONSUMER ? ":consumer:" : ":") + key;
    }
}
