package cc.tonyhook.davidia.wechat;

/** Remote response bodies and transport exceptions may contain secrets. */
public final class WechatException extends RuntimeException {
    public enum Failure {
        TIMEOUT,
        TRANSPORT,
        PROTOCOL,
        REJECTED
    }

    private final Failure failure;
    private final Integer code;

    WechatException(Failure failure) {
        super("WeChat request failed: " + failure);
        this.failure = failure;
        code = null;
    }

    WechatException(int code) {
        super("WeChat error " + code);
        failure = Failure.REJECTED;
        this.code = code;
    }

    public Failure failure() {
        return failure;
    }

    public Integer code() {
        return code;
    }
}
