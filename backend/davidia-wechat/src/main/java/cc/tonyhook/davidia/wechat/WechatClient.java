package cc.tonyhook.davidia.wechat;

/** Immutable credential context. The service owns all shared resources. */
public final class WechatClient {
    public record Identity(String openId, String unionId) {
        @Override
        public String toString() {
            return "Identity[redacted]";
        }
    }

    private final WechatService service;
    private final WechatCredential credential;

    WechatClient(WechatService service, WechatCredential credential) {
        this.service = service;
        this.credential = credential;
    }

    public Identity login(String code) {
        return service.login(credential, code);
    }
}
