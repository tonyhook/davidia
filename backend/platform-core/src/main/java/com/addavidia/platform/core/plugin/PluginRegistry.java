package com.addavidia.platform.core.plugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public final class PluginRegistry {
    private static final Pattern SLUG = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*");
    private static final Set<String> RESERVED = Set
            .of("core", "platform", "iam", "tenant", "flyway");
    private static final int MAX_PERMISSION_KEY_LENGTH = 255;
    private static final Pattern PERMISSION = Pattern
            .compile("[a-z][a-z0-9-]*:[a-z][a-z0-9-]*");

    private final Map<String, PluginDescriptor> installed;
    private final Map<String, PermissionResource> permissions;

    PluginRegistry(List<BusinessPlugin> plugins) {
        var active = new HashMap<String, PluginDescriptor>();
        var keys = new HashMap<String, PermissionResource>();

        for (var plugin : plugins) {
            var descriptor = plugin.descriptor();
            validate(descriptor);
            String slug = descriptor.slug();
            if (active.putIfAbsent(slug, descriptor) != null) {
                throw new IllegalStateException("Duplicate plugin slug: " + slug);
            }

            for (var resource : plugin.resources()) {
                switch (resource) {
                    case PermissionResource permission ->
                        registerPermission(slug, permission, keys);
                }
            }
        }

        installed = Map.copyOf(active);
        permissions = Map.copyOf(keys);
    }

    Map<String, PluginDescriptor> installed() {
        return installed;
    }

    Set<String> permissions() {
        return permissions.keySet();
    }

    public Map<String, PermissionResource> catalog() {
        return permissions;
    }

    public Optional<String> permissionOwner(String key) {
        if (key == null || !permissions.containsKey(key)) {
            return Optional.empty();
        }
        return Optional.of(key.substring(0, key.indexOf(':')));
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
        if (descriptor.name() == null || descriptor.name().isBlank()
                || descriptor.version() == null || descriptor.version().isBlank()) {
            throw new IllegalArgumentException("Missing name or version for plugin: " + slug);
        }
    }

    private static void registerPermission(
            String slug,
            PermissionResource resource,
            Map<String, PermissionResource> keys) {
        String permission = resource.key();
        if (permission == null || !PERMISSION.matcher(permission).matches()) {
            throw new IllegalArgumentException(
                    "Invalid relative permission for " + slug + ": " + permission);
        }

        String key = slug + ":" + permission;
        if (key.length() > MAX_PERMISSION_KEY_LENGTH) {
            throw new IllegalArgumentException("Permission key too long for " + slug);
        }
        if (keys.putIfAbsent(key, resource) != null) {
            throw new IllegalStateException("Duplicate permission: " + key);
        }
    }
}
