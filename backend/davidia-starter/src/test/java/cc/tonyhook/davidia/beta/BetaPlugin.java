package cc.tonyhook.davidia.beta;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;

public class BetaPlugin implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("beta", "Beta", "1");
    }
}
