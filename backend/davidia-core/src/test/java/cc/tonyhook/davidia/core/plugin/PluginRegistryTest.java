package cc.tonyhook.davidia.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class PluginRegistryTest {
    private record Plugin(PluginDescriptor descriptor,
            List<Permission> permissions, List<Client> clients) implements BusinessPlugin {
    }

    @Test
    void acceptsZeroPluginsAndEmptyDeclarations() {
        assertTrue(new PluginRegistry(List.of()).installed().isEmpty());

        BusinessPlugin empty = () -> new PluginDescriptor("empty", "Empty", "1");
        var registry = new PluginRegistry(List.of(empty));

        assertEquals(empty.descriptor(), registry.installed().get("empty"));
        assertTrue(registry.permissions().isEmpty());
        assertTrue(registry.clients("empty").isEmpty());
    }

    @Test
    void keepsClientDeclarationsLocalAndSeparateFromPermissions() {
        var platforms = EnumSet.of(ClientPlatform.IOS, ClientPlatform.ANDROID);
        var mobile = new Client("mobile", "Mobile", "移动应用", platforms);
        platforms.clear();

        var web = new Client("mobile", "Web", "移动网站", Set.of(ClientPlatform.WEB));
        var read = new Permission(
                Permission.Scope.TENANT,
                "record:read",
                "Read",
                "查看");

        var registry = new PluginRegistry(
                List.of(new Plugin(
                        new PluginDescriptor("alpha", "Alpha", "1"),
                        List.of(read),
                        List.of(mobile)),
                        withClients("beta", web),
                        plugin("empty")));

        assertEquals(Set.of(ClientPlatform.IOS, ClientPlatform.ANDROID), mobile.platforms());
        assertEquals(mobile, registry.clients("alpha").get("mobile"));
        assertEquals(web, registry.clients("beta").get("mobile"));
        assertTrue(registry.clients("empty").isEmpty());
        assertTrue(registry.clients("missing").isEmpty());
        assertEquals(Set.of("alpha:record:read"), registry.permissions());
        assertThrows(UnsupportedOperationException.class, registry.clients("alpha")::clear);
        assertThrows(UnsupportedOperationException.class, mobile.platforms()::clear);
    }

    @Test
    void rejectsDuplicateOrInvalidClientDeclarations() {
        var platforms = Set.of(ClientPlatform.WECHAT_MINI_PROGRAM);
        var client = new Client("miniapp", "Mini Program", "小程序", platforms);
        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(withClients("example", client, client))));

        for (var slug : List.of("", "other:app", "a/b", "a".repeat(33))) {
            var invalid = new Client(slug, "Mini Program", "小程序", platforms);
            assertThrows(IllegalArgumentException.class,
                    () -> new PluginRegistry(List.of(withClients("example", invalid))));
        }
        assertThrows(IllegalArgumentException.class,
                () -> new Client("app", " ", "小程序", platforms));
        assertThrows(IllegalArgumentException.class,
                () -> new Client("app", "App", null, platforms));
        assertThrows(IllegalArgumentException.class,
                () -> new Client("app", "App", "应用", Set.of()));
    }

    @Test
    void requiresBothPermissionNames() {
        assertThrows(IllegalArgumentException.class,
                () -> new Permission(
                        Permission.Scope.TENANT,
                        "record:read",
                        " ",
                        "查看记录"));
        assertThrows(IllegalArgumentException.class,
                () -> new Permission(
                        Permission.Scope.TENANT,
                        "record:read",
                        "Read records",
                        null));
    }

    @Test
    void scopesIdenticalKeysToTheirOwningPlugin() {
        var read = new Permission(
                Permission.Scope.TENANT,
                "record:read",
                "Read records",
                "查看记录");
        var registry = new PluginRegistry(
                List.of(plugin("example", read), plugin("other", read)));

        assertEquals(Set.of("example:record:read", "other:record:read"),
                registry.permissions());
        assertEquals(read, registry.catalog().get("example:record:read"));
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
    void catalogSeparatesBusinessAndTenantPermissionsAcrossPlugins() {
        var tenant = Permission.Scope.TENANT;
        var business = Permission.Scope.BUSINESS;
        var read = new Permission(tenant, "record:read", "Read", "查看");
        var edit = new Permission(business, "record:edit", "Edit", "编辑");
        var registry = new PluginRegistry(
                List.of(
                        plugin("alpha", read, edit),
                        plugin("alpha-new", read),
                        plugin("empty")));

        var entries = registry.catalog("alpha", tenant);
        assertEquals(Set.of("alpha:record:read"), entries.keySet());
        assertEquals(read, entries.get("alpha:record:read"));
        assertEquals(Set.of("alpha:record:edit"), registry.catalog("alpha", business).keySet());
        assertTrue(registry.catalog("empty", tenant).isEmpty());
        assertTrue(registry.catalog("missing", tenant).isEmpty());
        assertThrows(UnsupportedOperationException.class, entries::clear);
    }

    @Test
    void rejectsSameSlugEvenAcrossVersions() {
        BusinessPlugin newer = () -> new PluginDescriptor("example", "Renamed", "2");

        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(plugin("example"), newer)));
    }

    @Test
    void rejectsForeignNamespacesRolesAndDuplicatePermissions() {
        assertThrows(IllegalArgumentException.class,
                () -> new Permission(null, "record:read", "Read", "查看"));

        String[] invalidKeys = {"other:record:read", "ROLE_GLOBAL_ADMIN", "record:",
                "record:*", "record:" + "x".repeat(241)};
        for (var key : invalidKeys) {
            assertThrows(IllegalArgumentException.class,
                    () -> new PluginRegistry(
                            List.of(plugin("example",
                                    new Permission(
                                            Permission.Scope.TENANT,
                                            key,
                                            "Read",
                                            "查看")))));
        }

        var read = new Permission(
                Permission.Scope.TENANT,
                "record:read",
                "Read records",
                "查看记录");

        var other = new Permission(
                Permission.Scope.BUSINESS,
                "record:read",
                "Read",
                "查看");

        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(plugin("example", read, read))));
        assertThrows(IllegalStateException.class,
                () -> new PluginRegistry(List.of(plugin("example", read, other))));
    }

    private static BusinessPlugin plugin(String slug, Permission... permissions) {
        return new Plugin(
                new PluginDescriptor(slug, "Example", "1"),
                List.of(permissions),
                List.of());
    }

    private static BusinessPlugin withClients(String slug, Client... clients) {
        return new Plugin(
                new PluginDescriptor(slug, "Example", "1"),
                List.of(),
                List.of(clients));
    }
}
