package com.addavidia.platform.core.wechat;

import java.util.function.Supplier;

import com.addavidia.platform.core.crypto.SecretCipher;

public final class WechatService {
    private final WechatApi api;
    private final SecretCipher cipher;
    private final Supplier<Credentials> credentials;

    public WechatService(
            WechatApi api,
            SecretCipher cipher,
            Supplier<Credentials> credentials) {
        this.api = api;
        this.cipher = cipher;
        this.credentials = credentials;
    }

    public record Credentials(String appId, byte[] encryptedSecret) {
        @Override
        public String toString() {
            return "WechatCredentials";
        }
    }

    public WechatApi.Identity exchange(String code) {
        var current = credentials.get();
        String appId = current.appId();

        return api.exchange(appId, cipher.decrypt(appId, current.encryptedSecret()), code);
    }
}
