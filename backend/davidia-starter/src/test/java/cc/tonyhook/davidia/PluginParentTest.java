package cc.tonyhook.davidia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import org.junit.jupiter.api.Test;

class PluginParentTest {
    @Test
    void publicContractsExposeBothTheirTypeAndTheirClassFile() throws Exception {
        var parent = new PluginParent(getClass().getClassLoader(), false);
        String path = "cc/tonyhook/davidia/core/plugin/BusinessPlugin.class";

        assertSame(BusinessPlugin.class, parent.loadClass(BusinessPlugin.class.getName()));
        var resource = parent.getResource(path);
        assertNotNull(resource);
        assertEquals(List.of(resource), Collections.list(parent.getResources(path)));
    }

    @Test
    void coreImplementationIsHiddenEvenInTheSamePackage() throws Exception {
        var host = getClass().getClassLoader();
        var parent = new PluginParent(host, false);
        String name = "cc.tonyhook.davidia.core.plugin.PluginRegistry";
        String path = name.replace('.', '/') + ".class";

        assertNotNull(host.loadClass(name));
        assertNotNull(host.getResource(path));
        assertThrows(ClassNotFoundException.class, () -> parent.loadClass(name));
        assertNull(parent.getResource(path));
        assertTrue(Collections.list(parent.getResources(path)).isEmpty());
    }
}
