package com.addavidia.platform.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import com.addavidia.platform.other.OtherPlugin;
import com.addavidia.platform.sample.FixturePlugin;
import com.addavidia.platform.sample.nested.NestedPlugin;
import org.junit.jupiter.api.Test;

class PluginRegistryTest {
    @Test
    void acceptsZeroPluginsAndPluginsWithoutResources() {
        assertTrue(new PluginRegistry(List.of()).installed().isEmpty());

        var empty = plugin("empty");
        var registry = new PluginRegistry(List.of(empty));

        assertEquals(empty.descriptor(), registry.installed().get("empty"));
        assertTrue(registry.permissions().isEmpty());
    }

    @Test
    void resolvesClassesInTheEntryPackageAndItsSubpackages() {
        var registry = new PluginRegistry(List.of(plugin("example")));
        assertEquals("example", registry.pluginSlug(FixturePlugin.class));
        assertEquals("example", registry.pluginSlug(NestedPlugin.class));
        assertThrows(IllegalStateException.class, () -> registry.pluginSlug(OtherPlugin.class));
    }

    @Test
    void rejectsCoreAndOverlappingPluginPackages() {
        BusinessPlugin core = () -> new PluginDescriptor("sample", "Sample", "1");
        var parent = plugin("example");
        var nested = new NestedPlugin(new PluginDescriptor("nested", "Nested", "1"));
        assertThrows(IllegalStateException.class, () -> new PluginRegistry(List.of(core)));
        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(parent, plugin("other"))));
        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(parent, nested)));
        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(nested, parent)));
    }

    @Test
    void requiresBothPermissionNames() {
        assertThrows(IllegalArgumentException.class,
                () -> new PermissionResource("record:read", " ", "查看记录"));
        assertThrows(IllegalArgumentException.class,
                () -> new PermissionResource("record:read", "Read records", null));
    }

    @Test
    void scopesIdenticalKeysToTheirOwningPlugin() {
        var read = new PermissionResource("record:read", "Read records", "查看记录");
        var registry = new PluginRegistry(
                List.of(plugin("example", read),
                        new OtherPlugin(
                                new PluginDescriptor("other", "Other", "1"),
                                List.of(read))));

        assertEquals(Set.of("example:record:read", "other:record:read"),
                registry.permissions());
        assertEquals(read, registry.catalog().get("example:record:read"));
    }

    @Test
    void limitsTheFullPermissionKeyIncludingThePluginSlug() {
        String prefix = "example:";
        String key = "record:" + "a".repeat(255 - prefix.length() - "record:".length());
        var registry = new PluginRegistry(
                List.of(plugin("example", new PermissionResource(key, "Read", "查看"))));
        assertTrue(registry.permissions().contains(prefix + key));

        var oversized = new PermissionResource(key + "a", "Read", "查看");
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRegistry(List.of(plugin("example", oversized))));
    }

    @Test
    void rejectsInvalidDescriptors() {
        String[] invalidSlugs = {"", "core", "platform", "A", "a_b", "-a", "a--b", "a-",
                "a".repeat(33)};
        for (var slug : invalidSlugs) {
            assertThrows(IllegalArgumentException.class,
                    () -> new PluginRegistry(List.of(plugin(slug))));
        }

        PluginDescriptor[] invalidDescriptors = {new PluginDescriptor("example", " ", "1"),
                new PluginDescriptor("example", "Example", "")};
        for (var descriptor : invalidDescriptors) {
            assertThrows(IllegalArgumentException.class,
                    () -> new PluginRegistry(List.of(() -> descriptor)));
        }
    }

    @Test
    void rejectsSameSlugEvenAcrossVersions() {
        var newer = new OtherPlugin(new PluginDescriptor("example", "Renamed", "2"), List.of());

        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(plugin("example"), newer)));
    }

    @Test
    void rejectsForeignNamespacesRolesAndDuplicatePermissions() {
        String[] invalidKeys = {"other:record:read", "ROLE_GLOBAL_ADMIN", "record:",
                "record:*"};
        for (var key : invalidKeys) {
            assertThrows(IllegalArgumentException.class,
                    () -> new PluginRegistry(
                            List.of(plugin("example",
                                    new PermissionResource(key, "Read", "查看")))));
        }

        var read = new PermissionResource("record:read", "Read records", "查看记录");

        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(plugin("example", read, read))));
    }

    private static BusinessPlugin plugin(String slug, PluginResource... resources) {
        return new FixturePlugin(
                new PluginDescriptor(slug, "Example", "1"),
                List.of(resources));
    }
}
