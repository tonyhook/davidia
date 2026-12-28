package cc.tonyhook.davidia.alpha;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.BusinessRestController;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;
import cc.tonyhook.davidia.core.plugin.ClientRestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

public class AlphaPlugin implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("alpha", "Alpha", "1");
    }

    @BusinessRestController
    public static class Records {
        @GetMapping("/records")
        public String records() {
            return "alpha";
        }
    }

    @RestController
    public static class Unmanaged {
        @GetMapping("/records")
        public void records() {
        }
    }

    @BusinessRestController
    public static class Foreign {
        @GetMapping("/api/biz/beta/records")
        public void records() {
        }
    }

    @ClientRestController
    public static class Consumer {
        @GetMapping("/records")
        public String records() {
            return "consumer";
        }
    }
}
