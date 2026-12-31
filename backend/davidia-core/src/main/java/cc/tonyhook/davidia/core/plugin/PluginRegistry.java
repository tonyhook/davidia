package cc.tonyhook.davidia.core.plugin;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public final class PluginRegistry {
    private static final Pattern SLUG = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*");
    private static final Set<String> RESERVED = Set
            .of("core", "platform", "iam", "tenant", "flyway");
    private static final Pattern PERMISSION = Pattern
            .compile("[a-z][a-z0-9-]*:[a-z][a-z0-9-]*");

    private final Map<String, PluginDescriptor> installed;
    private final Map<String, Permission> permissions;
    private final Map<String, Map<String, Client>> clients;

    public PluginRegistry(List<BusinessPlugin> plugins) {
        var active = new HashMap<String, PluginDescriptor>();
        var keys = new HashMap<String, Permission>();
        var declarations = new HashMap<String, Map<String, Client>>();

        for (var plugin : plugins) {
            var descriptor = plugin.descriptor();
            validate(descriptor);

            String slug = descriptor.slug();
            if (active.putIfAbsent(slug, descriptor) != null) {
                throw new IllegalStateException("Duplicate plugin slug: " + slug);
            }

            for (var permission : plugin.permissions()) {
                registerPermission(slug, permission, keys);
            }

            var pluginClients = new TreeMap<String, Client>();
            for (var client : plugin.clients()) {
                registerClient(slug, client, pluginClients);
            }
            declarations.put(slug, Collections.unmodifiableMap(pluginClients));
        }

        installed = Map.copyOf(active);
        permissions = Map.copyOf(keys);
        clients = Map.copyOf(declarations);
    }

    public Map<String, PluginDescriptor> installed() {
        return installed;
    }

    public Map<String, Client> clients(String pluginSlug) {
        return clients.getOrDefault(pluginSlug, Map.of());
    }

    Set<String> permissions() {
        return permissions.keySet();
    }

    public Map<String, Permission> catalog() {
        return permissions;
    }

    public Map<String, Permission> catalog(
            String slug,
            Permission.Scope scope) {
        var result = new TreeMap<String, Permission>();
        String prefix = slug + ":";

        permissions.forEach((key, permission) -> {
            if (key.startsWith(prefix) && permission.scope() == scope) {
                result.put(key, permission);
            }
        });

        return Collections.unmodifiableMap(result);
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

    private static void registerClient(
            String pluginSlug,
            Client client,
            Map<String, Client> pluginClients) {
        String slug = client.slug();
        if (slug == null || slug.length() > 32 || !SLUG.matcher(slug).matches()) {
            throw new IllegalArgumentException(
                    "Invalid client slug for " + pluginSlug + ": " + slug);
        }
        if (pluginClients.putIfAbsent(slug, client) != null) {
            throw new IllegalStateException("Duplicate client for " + pluginSlug + ": " + slug);
        }
    }

    private static void registerPermission(
            String slug,
            Permission permission,
            Map<String, Permission> keys) {
        String relativeKey = permission.key();
        if (relativeKey == null || !PERMISSION.matcher(relativeKey).matches()) {
            throw new IllegalArgumentException(
                    "Invalid relative permission for " + slug + ": " + relativeKey);
        }

        String key = permission.qualifiedKey(slug);
        if (key.length() > 255) {
            throw new IllegalArgumentException(
                    "Qualified permission exceeds 255 characters: " + key);
        }

        if (keys.putIfAbsent(key, permission) != null) {
            throw new IllegalStateException("Duplicate permission: " + key);
        }
    }
}
