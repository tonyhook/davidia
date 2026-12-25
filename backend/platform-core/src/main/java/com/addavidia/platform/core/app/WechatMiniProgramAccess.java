package com.addavidia.platform.core.app;

import java.util.concurrent.ConcurrentHashMap;

import com.addavidia.platform.core.crypto.SecretCipher;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.wechat.WechatApi;
import com.addavidia.platform.core.wechat.WechatService;
import org.springframework.stereotype.Component;

@Component
public class WechatMiniProgramAccess {
    private final WechatClientRepository clients;
    private final WechatApi api;
    private final SecretCipher cipher;
    private final ConcurrentHashMap<Long, WechatService> services = new ConcurrentHashMap<>();

    WechatMiniProgramAccess(
            WechatClientRepository clients,
            WechatApi api,
            SecretCipher cipher) {
        this.clients = clients;
        this.api = api;
        this.cipher = cipher;
    }

    public record Entry(AppRoute route, WechatService wechat) {
    }

    public Entry resolve(String wechatAppId, String slug) {
        var route = clients.route(wechatAppId, slug)
                .orElseThrow(ResourceNotFoundException::new);

        var service = services.computeIfAbsent(route.clientId(), this::wechatService);
        return new Entry(route, service);
    }

    private WechatService wechatService(long clientId) {
        return new WechatService(
                api,
                cipher,
                () -> clients.credentials(clientId)
                        .orElseThrow(ResourceNotFoundException::new));
    }
}
