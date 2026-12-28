package cc.tonyhook.davidia.beta;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.BusinessRestController;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;
import org.springframework.web.bind.annotation.GetMapping;

public class BetaPlugin implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("beta", "Beta", "1");
    }

    @BusinessRestController
    public static class Records {
        @GetMapping("/records")
        public String records() {
            return "beta";
        }
    }
}
