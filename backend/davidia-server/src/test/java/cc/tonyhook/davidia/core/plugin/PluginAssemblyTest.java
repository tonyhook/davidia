package cc.tonyhook.davidia.core.plugin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import cc.tonyhook.davidia.server.DavidiaApplication;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.core.type.filter.AssignableTypeFilter;

class PluginAssemblyTest {
    @Test
    void discoversOnlyInstalledPlugins() {
        try (var context = new AnnotationConfigApplicationContext()) {
            var scanner = new ClassPathBeanDefinitionScanner(context, false);
            scanner.addIncludeFilter(new AssignableTypeFilter(BusinessPlugin.class));
            scanner.scan(DavidiaApplication.class.getPackageName());

            context.register(PluginRegistry.class);
            context.refresh();

            var registry = context.getBean(PluginRegistry.class);
            assertTrue(registry.installed().isEmpty());
            assertTrue(registry.permissions().isEmpty());
        }
    }
}
