package com.addavidia.platform.core.plugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
final class PluginRegistry {
    private static final Pattern SLUG = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*");
    private static final Set<String> RESERVED = Set
            .of("core", "platform", "iam", "tenant", "flyway");
    private static final Pattern PERMISSION = Pattern.compile("[a-z][a-z0-9-]*:[a-z][a-z0-9-]*");

    private final Map<String, PluginDescriptor> installed;
    private final Set<String> permissions;

    PluginRegistry(List<BusinessPlugin> plugins) {
        var active = new HashMap<String, PluginDescriptor>();
        var keys = new HashSet<String>();
        for (var plugin : plugins) {
            var descriptor = plugin.descriptor();
            validate(descriptor);
            String slug = descriptor.slug();
            if (active.putIfAbsent(slug, descriptor) != null) {
                throw new IllegalStateException("Duplicate plugin slug: " + slug);
            }
            for (var resource : plugin.resources()) {
                switch (resource) {
                    case PermissionResource(var key) -> registerPermission(slug, key, keys);
                }
            }
        }
        installed = Map.copyOf(active);
        permissions = Set.copyOf(keys);
    }

    private static void validate(PluginDescriptor descriptor) {
        if (descriptor == null) {
            throw new IllegalArgumentException("Missing plugin descriptor");
        }
        String slug = descriptor.slug();
        if (slug == null || slug.length() > 32 || !SLUG.matcher(slug).matches()
                || RESERVED.contains(slug)) {
            throw new IllegalArgumentException("Invalid or reserved plugin slug: " + slug);
        }
        if (descriptor.name() == null || descriptor.name().isBlank() || descriptor.version() == null
                || descriptor.version().isBlank()) {
            throw new IllegalArgumentException("Missing name or version for plugin: " + slug);
        }
    }

    private static void registerPermission(String slug, String permission, Set<String> keys) {
        if (permission == null || !PERMISSION.matcher(permission).matches()) {
            throw new IllegalArgumentException(
                    "Invalid relative permission for " + slug + ": " + permission);
        }
        String key = slug + ":" + permission;
        if (!keys.add(key)) {
            throw new IllegalStateException("Duplicate permission: " + key);
        }
    }

    Map<String, PluginDescriptor> installed() {
        return installed;
    }

    Set<String> permissions() {
        return permissions;
    }
}
