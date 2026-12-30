package cc.tonyhook.davidia;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.PluginBootstrap;
import jakarta.servlet.Servlet;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;

final class PluginServlet extends HttpServlet {
    private static final Logger log = LoggerFactory.getLogger(PluginServlet.class);

    private final BusinessPlugin plugin;
    private final String slug;
    private final String root;
    private volatile Servlet dispatcher;
    private boolean destroyed;

    PluginServlet(BusinessPlugin plugin) {
        this.plugin = plugin;
        slug = plugin.descriptor().slug();
        root = plugin.getClass().getPackageName();
    }

    void mount(ServletContext context) {
        var registration = context.addServlet("plugin-" + slug, this);
        if (registration == null || !registration.addMapping(
                "/api/biz/" + slug + "/*",
                "/api/client/" + slug + "/*").isEmpty()) {
            throw new IllegalStateException("Conflicting servlet for plugin " + slug);
        }
        registration.setLoadOnStartup(1);
    }

    boolean owns(Class<?> type) {
        String name = type.getPackageName();
        return type.getClassLoader() == plugin.getClass().getClassLoader()
                && (name.equals(root) || name.startsWith(root + "."));
    }

    void start(Environment host, PluginServices services) {
        var thread = Thread.currentThread();
        var previous = thread.getContextClassLoader();
        var loader = plugin.getClass().getClassLoader();
        try {
            thread.setContextClassLoader(loader);
            var adapter = ServiceLoader.load(PluginBootstrap.class, loader)
                    .findFirst()
                    .orElseThrow();
            var directory = Path
                    .of(host.getProperty("davidia.plugin-config-directory", "conf/plugins"));
            String location = "optional:"
                    + directory.resolve(slug + ".yml").toAbsolutePath().normalize().toUri();
            var servlet = adapter.start(plugin,
                    services.bind(plugin),
                    PluginWebScope.config(getServletConfig(), loader),
                    location);
            synchronized (this) {
                if (destroyed) {
                    servlet.destroy();
                } else {
                    dispatcher = servlet;
                }
            }
        } catch (Exception | LinkageError | ServiceConfigurationError failure) {
            log.error("Could not start plugin {}", slug, failure);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    ServletContext application() {
        return dispatcher.getServletConfig().getServletContext();
    }

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var servlet = dispatcher;
        if (servlet == null) {
            response.setStatus(503);
            return;
        }
        var thread = Thread.currentThread();
        var previous = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(plugin.getClass().getClassLoader());
            servlet.service(
                    new PluginWebScope(request, servlet.getServletConfig().getServletContext()),
                    response);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    @Override
    public synchronized void destroy() {
        destroyed = true;
        var servlet = dispatcher;
        dispatcher = null;
        if (servlet == null) {
            return;
        }
        var thread = Thread.currentThread();
        var previous = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(plugin.getClass().getClassLoader());
            servlet.destroy();
        } finally {
            thread.setContextClassLoader(previous);
        }
    }
}
