package cc.tonyhook.example.plugin;

import java.util.List;

import cc.tonyhook.davidia.core.plugin.PluginAccess;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/biz/example/tickets")
class TicketsController {
    private final ExamplePlugin plugin;
    private final PluginAccess access;

    TicketsController(ExamplePlugin plugin, PluginAccess access) {
        this.plugin = plugin;
        this.access = access;
    }

    @GetMapping
    List<String> tickets() {
        access.requireBusinessUser(plugin, ExamplePlugin.READ_TICKETS);

        return List.of();
    }
}
