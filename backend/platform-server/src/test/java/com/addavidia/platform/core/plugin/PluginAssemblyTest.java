package com.addavidia.platform.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.util.ClassUtils;

class PluginAssemblyTest {
    @Test
    void discoversOnlyInstalledPlugins() {
        try (var context = new AnnotationConfigApplicationContext()) {
            var scanner = new ClassPathBeanDefinitionScanner(context, false);
            scanner.addIncludeFilter(new AssignableTypeFilter(BusinessPlugin.class));
            scanner.scan("com.addavidia.platform.example");
            context.register(PluginRegistry.class);
            context.refresh();

            var registry = context.getBean(PluginRegistry.class);
            if (ClassUtils.isPresent("com.addavidia.platform.example.ExamplePlugin",
                    getClass().getClassLoader())) {
                assertEquals(Set.of("example"), registry.installed().keySet());
                assertEquals(Set.of("example:record:read",
                        "example:record:create",
                        "example:record:delete",
                        "example:report:read"), registry.permissions());
            } else {
                assertTrue(registry.installed().isEmpty());
                assertTrue(registry.permissions().isEmpty());
            }
        }
    }
}
