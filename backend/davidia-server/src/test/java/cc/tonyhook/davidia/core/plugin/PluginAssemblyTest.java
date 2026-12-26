package cc.tonyhook.davidia.core.plugin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import cc.tonyhook.davidia.server.DavidiaApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;

class PluginAssemblyTest {
    @Test
    void discoversOnlyInstalledPlugins() {
        var app = new SpringApplication(DavidiaApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);

        try (var context = app.run()) {
            var registry = context.getBean(PluginRegistry.class);
            assertTrue(registry.installed().isEmpty());
            assertTrue(registry.permissions().isEmpty());
        }
    }
}
