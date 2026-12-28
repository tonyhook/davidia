package cc.tonyhook.davidia.core.client;

import cc.tonyhook.davidia.wechat.WechatService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class WechatConfiguration {
    @Bean
    WechatService wechatService() {
        return new WechatService();
    }
}
