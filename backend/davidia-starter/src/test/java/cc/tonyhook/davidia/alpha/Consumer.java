package cc.tonyhook.davidia.alpha;

import cc.tonyhook.davidia.core.plugin.ClientRestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;

@ClientRestController
public class Consumer {
    @GetMapping("/invalid")
    public String invalid() {
        throw new IllegalArgumentException();
    }

    @PreAuthorize("denyAll()")
    @GetMapping("/denied")
    public String denied() {
        throw new AssertionError("Method authorization missing");
    }

    @GetMapping("/records")
    public String records() {
        return "consumer";
    }
}
