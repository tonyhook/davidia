package cc.tonyhook.davidia.alpha;

import cc.tonyhook.davidia.core.plugin.BusinessRestController;
import cc.tonyhook.davidia.wechat.WechatService;
import org.springframework.web.bind.annotation.GetMapping;

@BusinessRestController
record Records(WechatService wechat) {
    @GetMapping("/records")
    public String records() {
        return "alpha";
    }
}
