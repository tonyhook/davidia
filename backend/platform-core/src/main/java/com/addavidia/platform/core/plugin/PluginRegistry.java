package com.addavidia.platform.core.plugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.aop.support.AopUtils;
import org.springframework.stereotype.Component;

@Component
public final class PluginRegistry {
    private static final String ROOT = "com.addavidia.platform";
    private static final String CORE = ROOT + ".core";
    private static final Pattern SLUG = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*");
    private static final Set<String> RESERVED = Set
            .of("core", "platform", "iam", "tenant", "flyway");
    private static final int MAX_PERMISSION_KEY_LENGTH = 255;
    private static final Pattern PERMISSION = Pattern
            .compile("[a-z][a-z0-9-]*:[a-z][a-z0-9-]*");

    private final Map<String, PluginDescriptor> installed;
    private final Map<String, String> entryPackages;
    private final Map<String, PermissionResource> permissions;

    PluginRegistry(List<BusinessPlugin> plugins) {
        var active = new HashMap<String, PluginDescriptor>();
        var packages = new HashMap<String, String>();
        var keys = new HashMap<String, PermissionResource>();

        for (var plugin : plugins) {
            var descriptor = plugin.descriptor();
            validate(descriptor);
            String slug = descriptor.slug();
            if (active.putIfAbsent(slug, descriptor) != null) {
                throw new IllegalStateException("Duplicate plugin slug: " + slug);
            }

            String root = AopUtils.getTargetClass(plugin).getPackageName();
            validatePackage(root, packages.values());
            packages.put(slug, root);

            for (var resource : plugin.resources()) {
                switch (resource) {
                    case PermissionResource permission ->
                        registerPermission(slug, permission, keys);
                }
            }
        }

        installed = Map.copyOf(active);
        entryPackages = Map.copyOf(packages);
        permissions = Map.copyOf(keys);
    }

    public Map<String, PluginDescriptor> installed() {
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

    public String pluginSlug(Class<?> type) {
        return entryPackages.keySet()
                .stream()
                .filter(slug -> owns(slug, type))
                .findFirst()
                .orElseThrow(
                        () -> new IllegalStateException("No plugin owns " + type.getName()));
    }

    boolean owns(String slug, Class<?> type) {
        String root = entryPackages.get(slug);
        return root != null && contains(root, type.getPackageName());
    }

    static boolean isPlatformClass(Class<?> type) {
        return contains(ROOT, type.getPackageName());
    }

    static boolean isCoreClass(Class<?> type) {
        String name = type.getPackageName();
        return name.equals(ROOT) || contains(CORE, name);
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

    private static void validatePackage(String root, Iterable<String> registered) {
        if (!root.startsWith(ROOT + ".") || contains(CORE, root)) {
            throw new IllegalStateException("Invalid plugin package: " + root);
        }
        for (String other : registered) {
            if (contains(other, root) || contains(root, other)) {
                throw new IllegalStateException(
                        "Overlapping plugin packages: " + root + ", " + other);
            }
        }
    }

    private static boolean contains(String root, String name) {
        return name.equals(root) || name.startsWith(root + ".");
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
