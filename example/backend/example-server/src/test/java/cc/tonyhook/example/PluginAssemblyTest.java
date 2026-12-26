package cc.tonyhook.example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Permission;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class PluginAssemblyTest {
    @Test
    void discoversTheRecordsPlugin() {
        var application = ExampleApplication.class.getAnnotation(SpringBootApplication.class);
        try (var context = new AnnotationConfigApplicationContext()) {
            for (var entry : application.scanBasePackageClasses()) {
                context.scan(entry.getPackageName());
            }
            context.refresh();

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
