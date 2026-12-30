package cc.tonyhook.davidia;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;

final class PluginRuntime {
    private final List<PluginServlet> servlets;
    private final Environment environment;
    private final PluginServices services;
    private final ExecutorService startups = Executors.newVirtualThreadPerTaskExecutor();

    PluginRuntime(
            List<PluginServlet> servlets,
            Environment environment,
            PluginServices services) {
        this.servlets = servlets;
        this.environment = environment;
        this.services = services;
    }

    @EventListener(ApplicationReadyEvent.class)
    void start() {
        for (var servlet : servlets) {
            startups.execute(() -> servlet.start(environment, services));
        }
        startups.shutdown();
    }

    @PreDestroy
    void stop() {
        // Finish or interrupt runners before releasing services borrowed from Core.
        startups.shutdownNow();
        startups.close();
        servlets.forEach(PluginServlet::destroy);
    }
}
