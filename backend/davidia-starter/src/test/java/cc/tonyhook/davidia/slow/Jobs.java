package cc.tonyhook.davidia.slow;

import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class Jobs implements ApplicationRunner {
    private final SlowPlugin plugin;

    Jobs(SlowPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run(ApplicationArguments arguments) throws Exception {
        plugin.running.countDown();
        if (!plugin.release.await(20, TimeUnit.SECONDS) || plugin.fail) {
            throw new IllegalStateException("Runner failed");
        }
    }

    @Scheduled(fixedDelay = 60000)
    void tick() {
        plugin.scheduled.countDown();
    }

    @EventListener(ApplicationReadyEvent.class)
    void ready() {
        plugin.ready.countDown();
    }

    @PreDestroy
    void close() {
        plugin.owned.incrementAndGet();
        plugin.closed.countDown();
    }
}
