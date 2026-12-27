package cc.tonyhook.example.plugin;

import java.util.List;

import cc.tonyhook.davidia.core.plugin.PluginAccess;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/biz/example/tenants/{tenantId}/records")
class RecordsController {
    private final ExamplePlugin plugin;
    private final PluginAccess access;

    RecordsController(ExamplePlugin plugin, PluginAccess access) {
        this.plugin = plugin;
        this.access = access;
    }

    @GetMapping
    List<String> records(@PathVariable long tenantId) {
        access.requireTenantMember(plugin, tenantId, ExamplePlugin.READ_RECORDS);

        return List.of();
    }
}
