package com.addavidia.platform.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.util.ClassUtils;

class PluginAssemblyTest {
    @Test
    void discoversOnlyInstalledPlugins() {
        try (var context = new AnnotationConfigApplicationContext(
                "com.addavidia.platform.core.plugin", "com.addavidia.platform.example")) {
            var registry = context.getBean(PluginRegistry.class);
            if (ClassUtils.isPresent(
                    "com.addavidia.platform.example.ExamplePlugin",
                    getClass().getClassLoader())) {
                assertEquals(Set.of("example"), registry.installed().keySet());
                assertEquals(Set.of("example:record:read"), registry.permissions());
            } else {
                assertTrue(registry.installed().isEmpty());
                assertTrue(registry.permissions().isEmpty());
            }
        }
    }
}
