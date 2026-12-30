package cc.tonyhook.davidia.metrics;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;

public record JdbcPlugin(String slug) implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor(slug, slug, "1");
    }
}
