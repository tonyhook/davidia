package cc.tonyhook.davidia.core.plugin;

import cc.tonyhook.davidia.wechat.WechatClient;

public interface ManagedWechatService {
    WechatClient requireWechatClient(ClientDeployment clientDeployment);
}
