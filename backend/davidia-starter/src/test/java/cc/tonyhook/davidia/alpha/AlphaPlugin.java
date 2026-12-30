package cc.tonyhook.davidia.alpha;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;

public class AlphaPlugin implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("alpha", "Alpha", "1");
    }
}
