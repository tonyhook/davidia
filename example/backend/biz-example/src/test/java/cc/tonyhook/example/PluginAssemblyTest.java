package cc.tonyhook.example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Client;
import cc.tonyhook.davidia.core.plugin.ClientPlatform;
import cc.tonyhook.davidia.core.plugin.Permission;
import org.junit.jupiter.api.Test;

class PluginAssemblyTest {
    @Test
    void registersOnlyTheSelectedDeclaration() {
        var plugins = ServiceLoader.load(BusinessPlugin.class).stream().toList();
        assertEquals(1, plugins.size());
        var plugin = plugins.getFirst().get();
        assertEquals("example", plugin.descriptor().slug());
        assertEquals(
                List.of(new Permission(
                        Permission.Scope.TENANT,
                        "record:read",
                        "Read records",
                        "查看记录"),
                        new Permission(
                                Permission.Scope.BUSINESS,
                                "ticket:read",
                                "Read support tickets",
                                "查看客服工单")),
                plugin.permissions());
        assertEquals(
                List.of(new Client(
                        "miniapp",
                        "Records",
                        "示例记录",
                        Set.of(ClientPlatform.WECHAT_MINI_PROGRAM))),
                plugin.clients());
    }
}
