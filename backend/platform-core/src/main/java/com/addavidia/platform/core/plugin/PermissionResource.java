package com.addavidia.platform.core.plugin;

/** A relative resource:action key. The platform supplies the namespace. */
public record PermissionResource(String key, String en, String zh) implements PluginResource {
    public PermissionResource {
        if (en == null || en.isBlank() || zh == null || zh.isBlank()) {
            throw new IllegalArgumentException("Permission labels required");
        }
    }
}
