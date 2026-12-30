package cc.tonyhook.example.plugin;

import java.util.List;

import cc.tonyhook.davidia.core.plugin.BusinessRestController;
import cc.tonyhook.davidia.core.plugin.PluginAccess;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@BusinessRestController
@RequestMapping("/tickets")
class TicketsController {
    private final PluginAccess access;

    TicketsController(PluginAccess access) {
        this.access = access;
    }

    @GetMapping
    List<String> tickets() {
        access.requireBusinessUser(ExamplePlugin.READ_TICKETS);

        return List.of();
    }
}
