package cc.tonyhook.example.plugin;

import java.util.List;
import java.util.Set;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Client;
import cc.tonyhook.davidia.core.plugin.ClientPlatform;
import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;
import org.springframework.stereotype.Component;

@Component
public class ExamplePlugin implements BusinessPlugin {
    static final Permission READ_RECORDS = new Permission(
            Permission.Scope.TENANT,
            "record:read",
            "Read records",
            "查看记录");

    static final Permission READ_TICKETS = new Permission(
            Permission.Scope.BUSINESS,
            "ticket:read",
            "Read support tickets",
            "查看客服工单");

    private static final Client MINIAPP = new Client(
            "miniapp",
            "Records",
            "示例记录",
            Set.of(ClientPlatform.WECHAT_MINI_PROGRAM));

    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("example", "Example", "0.0.1-SNAPSHOT");
    }

    @Override
    public List<Permission> permissions() {
        return List.of(READ_RECORDS, READ_TICKETS);
    }

    @Override
    public List<Client> clients() {
        return List.of(MINIAPP);
    }
}
