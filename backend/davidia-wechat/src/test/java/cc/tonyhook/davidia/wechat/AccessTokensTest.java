package cc.tonyhook.davidia.wechat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

class AccessTokensTest {
    private final WechatCredential credential = new WechatCredential("app", "first");
    private final AtomicInteger fetches = new AtomicInteger();
    private final AccessTokens tokens = new AccessTokens(
            Clock.systemUTC(),
            key -> new AccessTokens.Token(
                    "token" + fetches.incrementAndGet(),
                    Instant.MAX));

    @Test
    void coordinatesConcurrentRequestsAndReusesTheNewGeneration() throws Exception {
        var barrier = new CyclicBarrier(2);
        Function<String, String> request = token -> {
            if (token.equals("token1")) {
                try {
                    barrier.await(3, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                throw new WechatException(42001);
            }
            return token;
        };

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = executor.submit(() -> tokens.use(credential, request));
            var b = executor.submit(() -> tokens.use(credential, request));
            assertEquals("token2", a.get());
            assertEquals("token2", b.get());
        }
        assertEquals(2, fetches.get());
    }

    @Test
    void fetchesAgainAfterExpiryAndRecoversFromFailedFetch() {
        var cache = new AccessTokens(Clock.systemUTC(), key -> {
            int count = fetches.incrementAndGet();
            if (count == 2) {
                throw new WechatException(40125);
            }
            return new AccessTokens.Token(
                    "token" + count,
                    count == 1 ? Instant.EPOCH : Instant.MAX);
        });

        assertEquals("token1", cache.use(credential, Function.identity()));
        assertThrows(WechatException.class, () -> cache.use(credential, Function.identity()));
        assertEquals("token3", cache.use(credential, Function.identity()));
    }

    @Test
    void rotatesCredentialsWithoutReusingOldTokens() {
        assertEquals("token1", tokens.use(credential, Function.identity()));
        assertEquals("token2",
                tokens.use(new WechatCredential("app", "second"), Function.identity()));
        assertEquals("token3",
                tokens.use(new WechatCredential("other", "first"), Function.identity()));
        assertEquals("token2",
                tokens.use(new WechatCredential("app", "second"), Function.identity()));
    }

    @Test
    void retriesOnlyTokenFailuresAndOnlyOnce() {
        assertThrows(WechatException.class, () -> tokens.use(credential, token -> {
            throw new WechatException(40029);
        }));
        assertEquals(1, fetches.get());
        assertThrows(WechatException.class, () -> tokens.use(credential, token -> {
            throw new WechatException(40001);
        }));
        assertEquals(2, fetches.get());
    }
}
