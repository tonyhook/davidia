package com.addavidia.platform.core.app;

import com.addavidia.platform.core.wechat.WechatService;

public class AppWebFixtures extends WechatMiniProgramAccess {
    public AppWebFixtures() {
        super(null, null, null);
    }

    @Override
    public Entry resolve(String wechatAppId, String slug) {
        return new Entry(
                new AppRoute(new AppScope(1, 10, 100), wechatAppId.equals("wxA") ? 1 : 2, 0, 0),
                new WechatService(null, null, null));
    }
}
