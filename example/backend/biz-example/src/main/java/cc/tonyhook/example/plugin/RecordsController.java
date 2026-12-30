package cc.tonyhook.example.plugin;

import java.util.List;

import cc.tonyhook.davidia.core.plugin.BusinessRestController;
import cc.tonyhook.davidia.core.plugin.PluginAccess;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@BusinessRestController
@RequestMapping("/tenants/{tenantId}/records")
class RecordsController {
    private final PluginAccess access;

    RecordsController(PluginAccess access) {
        this.access = access;
    }

    @GetMapping
    List<String> records(@PathVariable long tenantId) {
        access.requireTenantMember(tenantId, ExamplePlugin.READ_RECORDS);

        return List.of();
    }
}
