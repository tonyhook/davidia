package com.addavidia.platform.core.plugin;

/** A relative resource:action key. The platform supplies the namespace. */
public record PermissionResource(String key) implements PluginResource {
}
