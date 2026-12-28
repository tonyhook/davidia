package cc.tonyhook.davidia.wechat;

/** Immutable credential context. The service owns all shared resources. */
public final class WechatClient {
    public record Identity(String openId, String unionId) {
        @Override
        public String toString() {
            return "Identity[redacted]";
        }
    }

    public record PhoneNumber(String phoneNumber, String purePhoneNumber, String countryCode) {
        @Override
        public String toString() {
            return "PhoneNumber[redacted]";
        }
    }

    public enum Environment {
        RELEASE,
        TRIAL,
        DEVELOP
    }

    public record CodeOptions(String scene, String page, boolean checkPath,
            Environment environment) {
        public CodeOptions {
            if (scene == null || scene.isBlank() || scene.length() > 32
                    || page == null || page.isBlank() || page.startsWith("/")
                    || page.contains("?")
                    || environment == null) {
                throw new IllegalArgumentException("Invalid Mini Program code options");
            }
        }

        @Override
        public String toString() {
            return "CodeOptions[redacted]";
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

    public PhoneNumber phoneNumber(String code) {
        return service.phoneNumber(credential, code);
    }

    public byte[] unlimitedQRCode(CodeOptions options) {
        return service.unlimitedQRCode(credential, options);
    }
}
