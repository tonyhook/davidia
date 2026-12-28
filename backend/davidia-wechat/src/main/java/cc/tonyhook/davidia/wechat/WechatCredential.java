package cc.tonyhook.davidia.wechat;

public record WechatCredential(String appId, String secret) {
    public WechatCredential {
        if (appId == null || !appId.matches("[a-zA-Z0-9_-]{1,64}")
                || secret == null || !secret.matches("[!-~]{1,256}")) {
            throw new IllegalArgumentException("Invalid WeChat credentials");
        }
    }

    @Override
    public String toString() {
        return "WechatCredential[redacted]";
    }
}
