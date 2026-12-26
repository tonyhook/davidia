package cc.tonyhook.example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Permission;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;

class PluginAssemblyTest {
    @Test
    void discoversTheRecordsPlugin() {
        var app = new SpringApplication(ExampleApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);

        try (var context = app.run()) {
            var plugin = context.getBean(BusinessPlugin.class);
            assertEquals("example", plugin.descriptor().slug());
            assertEquals(
                    List.of(new Permission(
                            Permission.Scope.TENANT,
                            "record:read",
                            "Read records",
                            "查看记录")),
                    plugin.permissions());
        }
    }
}
