package cc.tonyhook.davidia.wechat;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

final class AccessTokens {
    private static final int SWEEP_SECONDS = 60;

    record Token(String value, Instant expires) {
        @Override
        public String toString() {
            return "Token[redacted]";
        }
    }

    private final Clock clock;
    private final Function<WechatCredential, Token> fetch;
    private final ConcurrentHashMap<WechatCredential, Slot> slots = new ConcurrentHashMap<>();
    private final AtomicLong nextSweep = new AtomicLong();

    AccessTokens(Clock clock, Function<WechatCredential, Token> fetch) {
        this.clock = clock;
        this.fetch = fetch;
    }

    <T> T use(WechatCredential credential, Function<String, T> request) {
        evictExpired();
        Token current = obtain(credential, null);

        try {
            return request.apply(current.value());
        } catch (WechatException ex) {
            Integer code = ex.code();
            if (code == null || (code != 40001 && code != 42001)) {
                throw ex;
            }
        }

        return request.apply(obtain(credential, current).value());
    }

    private Token obtain(WechatCredential credential, Token rejected) {
        while (true) {
            var slot = slots.computeIfAbsent(credential, ignored -> new Slot());
            var token = slot.current;
            if (usable(token, rejected)) {
                return token;
            }

            synchronized (slot) {
                if (slots.get(credential) != slot) {
                    continue;
                }

                // A delayed failure can refer to the generation another request replaced.
                if (!usable(slot.current, rejected)) {
                    slot.current = null;
                    try {
                        slot.current = fetch.apply(credential);
                    } catch (RuntimeException ex) {
                        slots.remove(credential, slot);
                        throw ex;
                    }
                }
                return slot.current;
            }
        }
    }

    private boolean usable(Token token, Token rejected) {
        return token != null && token != rejected && clock.instant().isBefore(token.expires());
    }

    private void evictExpired() {
        long now = clock.instant().getEpochSecond();
        long next = nextSweep.get();
        if (now < next || !nextSweep.compareAndSet(next, now + SWEEP_SECONDS)) {
            return;
        }

        slots.forEach((credential, slot) -> {
            var token = slot.current;
            if (token != null && token.expires().getEpochSecond() <= now) {
                synchronized (slot) {
                    if (slot.current == token) {
                        slots.remove(credential, slot);
                    }
                }
            }
        });
    }

    private static final class Slot {
        volatile Token current;
    }
}
