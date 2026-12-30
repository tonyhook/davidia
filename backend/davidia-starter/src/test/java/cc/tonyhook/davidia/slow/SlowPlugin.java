package cc.tonyhook.davidia.slow;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;

public class SlowPlugin implements BusinessPlugin, AutoCloseable {
    public final CountDownLatch running = new CountDownLatch(1);
    public final CountDownLatch scheduled = new CountDownLatch(1);
    public final CountDownLatch release = new CountDownLatch(1);
    public final CountDownLatch ready = new CountDownLatch(1);
    public final CountDownLatch closed = new CountDownLatch(1);
    public final AtomicInteger owned = new AtomicInteger();
    public final AtomicInteger borrowed = new AtomicInteger();
    public boolean fail;

    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("slow", "Slow", "1");
    }

    @Override
    public void close() {
        borrowed.incrementAndGet();
    }
}
