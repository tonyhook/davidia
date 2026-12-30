package cc.tonyhook.davidia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.ServiceLoader;
import java.util.zip.ZipInputStream;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/** One installation per host, including when two hosts use the same business archive. */
final class PluginBundles implements AutoCloseable {
    private final List<URLClassLoader> loaders = new ArrayList<>();
    private final List<Path> paths = new ArrayList<>();

    void install(DefaultListableBeanFactory factory) {
        try {
            var host = factory.getBeanClassLoader();
            for (var url : Collections.list(host.getResources("META-INF/davidia/plugin.zip"))) {
                var plugin = load(url, host);
                String key = BusinessPlugin.class.getName() + "." + plugin.descriptor().slug();
                factory.registerSingleton(key, plugin);
                if (plugin instanceof AutoCloseable owned) {
                    factory.registerDisposableBean(key, owned::close);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private BusinessPlugin load(URL bundle, ClassLoader host) throws IOException {
        Path directory = Files.createTempDirectory("davidia-");
        paths.add(directory);
        List<URL> jars = new ArrayList<>();
        boolean privateFramework = false;
        try (var in = new ZipInputStream(bundle.openStream())) {
            for (var entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                String name = entry.getName();
                if (entry.isDirectory()) {
                    continue;
                }
                if (!name.endsWith(".jar") || name.contains("/") || name.contains("\\")
                        || name.contains(":")) {
                    throw new IOException("Invalid plugin library " + name);
                }
                Path file = directory.resolve(name);
                paths.add(file);
                Files.copy(in, file);
                jars.add(file.toUri().toURL());
                privateFramework |= name.startsWith("davidia-plugin-");
            }
        }
        var loader = new URLClassLoader(
                jars.toArray(URL[]::new),
                new PluginParent(host, !privateFramework));
        loaders.add(loader);
        var thread = Thread.currentThread();
        var previous = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(loader);
            var declarations = ServiceLoader.load(BusinessPlugin.class, loader)
                    .stream()
                    .toList();
            if (declarations.size() != 1) {
                throw new IllegalArgumentException("One BusinessPlugin required in " + bundle);
            }
            return declarations.getFirst().get();
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    @Override
    public void close() throws IOException {
        IOException failure = null;
        for (var loader : loaders.reversed()) {
            try {
                loader.close();
            } catch (IOException e) {
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }
        for (var file : paths.reversed()) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }
        loaders.clear();
        paths.clear();
        if (failure != null) {
            throw failure;
        }
    }
}
