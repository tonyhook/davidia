package com.addavidia.platform.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class PluginRegistryTest {
    private record Plugin(PluginDescriptor descriptor,
            List<PluginResource> resources) implements BusinessPlugin {
    }

    private static BusinessPlugin plugin(String slug, PluginResource... resources) {
        return new Plugin(new PluginDescriptor(slug, "Example", "1"), List.of(resources));
    }

    @Test
    void acceptsZeroPluginsAndPluginsWithoutResources() {
        assertTrue(new PluginRegistry(List.of()).installed().isEmpty());
        BusinessPlugin empty = () -> new PluginDescriptor("empty", "Empty", "1");
        var registry = new PluginRegistry(List.of(empty));
        assertEquals(empty.descriptor(), registry.installed().get("empty"));
        assertTrue(registry.permissions().isEmpty());
    }

    @Test
    void scopesIdenticalKeysToTheirOwningPlugin() {
        var read = new PermissionResource("record:read");
        var registry = new PluginRegistry(List.of(plugin("example", read), plugin("other", read)));
        assertEquals(Set.of("example:record:read", "other:record:read"), registry.permissions());
    }

    @Test
    void rejectsInvalidDescriptors() {
        for (var slug : List
                .of("", "core", "platform", "A", "a_b", "-a", "a--b", "a-", "a".repeat(33))) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new PluginRegistry(List.of(plugin(slug))));
        }
        for (var descriptor : List.of(
                new PluginDescriptor("example", " ", "1"),
                new PluginDescriptor("example", "Example", ""))) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new PluginRegistry(List.of(() -> descriptor)));
        }
    }

    @Test
    void rejectsSameSlugEvenAcrossVersions() {
        BusinessPlugin newer = () -> new PluginDescriptor("example", "Renamed", "2");
        assertThrows(
                IllegalStateException.class,
                () -> new PluginRegistry(List.of(plugin("example"), newer)));
    }

    @Test
    void rejectsForeignNamespacesRolesAndDuplicatePermissions() {
        for (var key : List.of("other:record:read", "ROLE_GLOBAL_ADMIN", "record:", "record:*")) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new PluginRegistry(
                            List.of(plugin("example", new PermissionResource(key)))));
        }
        var read = new PermissionResource("record:read");
        assertThrows(
                IllegalStateException.class,
                () -> new PluginRegistry(List.of(plugin("example", read, read))));
    }
}
