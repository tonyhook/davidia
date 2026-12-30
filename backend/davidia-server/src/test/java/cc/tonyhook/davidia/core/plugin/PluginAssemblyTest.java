package cc.tonyhook.davidia.core.plugin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cc.tonyhook.davidia.DavidiaHost;
import cc.tonyhook.davidia.server.DavidiaApplication;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotatedElementUtils;

class PluginAssemblyTest {
    @Test
    void platformStartsWithoutBusinessImportsOrPackageScanning() {
        var application = DavidiaApplication.class;
        assertTrue(application.isAnnotationPresent(DavidiaHost.class));
        assertFalse(application.isAnnotationPresent(Import.class));
        assertFalse(AnnotatedElementUtils.hasAnnotation(application, ComponentScan.class));
    }
}
