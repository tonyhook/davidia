package cc.tonyhook.davidia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Set;
import java.util.stream.Collectors;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;

/** Never inherit Core's component scans, migrations or Boot auto-configuration imports. */
final class PluginParent extends ClassLoader {
    private final ClassLoader host;
    private final Set<String> shared;

    PluginParent(ClassLoader host, boolean shareFramework) throws IOException {
        super(ClassLoader.getPlatformClassLoader());
        this.host = host;
        if (shareFramework) {
            try (var in = host.getResourceAsStream("META-INF/davidia/framework.list")) {
                if (in == null) {
                    throw new IOException("Missing Davidia framework index");
                }
                shared = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                        .filter(n -> n.endsWith(".jar"))
                        .collect(Collectors.toUnmodifiableSet());
            }
        } else {
            shared = Set.of();
        }
    }

    private boolean visible(URL url) {
        if (url == null) {
            return false;
        }
        String path = url.toExternalForm();
        int end = path.lastIndexOf("!/");
        if (end < 0) {
            return false;
        }
        String file = path.substring(path.lastIndexOf('/', end) + 1, end);
        return shared.contains(file);
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        if (name.startsWith("jakarta.servlet.") || name.startsWith("jakarta.el.")
                || name.startsWith("jakarta.websocket.")
                || name.startsWith("jakarta.annotation.")
                || name.startsWith("org.slf4j.") || name.startsWith("ch.qos.logback.")
                || name.startsWith("cc.tonyhook.davidia.wechat.")) {
            return host.loadClass(name);
        }
        if (!shared.isEmpty() && visible(host.getResource(name.replace('.', '/') + ".class"))) {
            return host.loadClass(name);
        }
        // Public contracts keep their original package names. Core implementations
        // and Spring MVC annotations in that namespace belong to different JARs.
        if (name.startsWith("cc.tonyhook.davidia.core.")) {
            Class<?> type = host.loadClass(name);
            var api = BusinessPlugin.class.getProtectionDomain().getCodeSource();
            if (api != null && api.equals(type.getProtectionDomain().getCodeSource())) {
                return type;
            }
        }
        throw new ClassNotFoundException(name);
    }

    @Override
    protected Enumeration<URL> findResources(String name) throws IOException {
        // Spring reads interface metadata while scanning plugin components.
        if (name.startsWith("cc/tonyhook/davidia/core/") && name.endsWith(".class")
                && name.matches("[a-zA-Z0-9_$/]+[.]class")) {
            String binaryName = name.substring(0, name.length() - 6).replace('/', '.');
            try {
                Class<?> type = findClass(binaryName);
                var api = BusinessPlugin.class.getProtectionDomain().getCodeSource();
                if (api != null && api.equals(type.getProtectionDomain().getCodeSource())) {
                    var resource = type.getResource("/" + name);
                    if (resource != null) {
                        return Collections.enumeration(Collections.singleton(resource));
                    }
                }
            } catch (ClassNotFoundException ignored) {
                // Host implementation classes stay private.
            }
        }

        if (shared.isEmpty()) {
            return Collections.emptyEnumeration();
        }
        return Collections.enumeration(Collections.list(host.getResources(name))
                .stream()
                .filter(this::visible)
                .toList());
    }

    @Override
    protected URL findResource(String name) {
        try {
            var matches = findResources(name);
            return matches.hasMoreElements() ? matches.nextElement() : null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
