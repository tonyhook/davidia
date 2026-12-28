package cc.tonyhook.davidia.wechat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ConcurrentLinkedQueue;

import cc.tonyhook.davidia.wechat.WechatException.Failure;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WechatServiceTest {
    private final WechatCredential credential = new WechatCredential("demo", "sample+secret");
    private final ConcurrentLinkedQueue<String> requests = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<byte[]> responses = new ConcurrentLinkedQueue<>();
    private HttpServer server;
    private WechatService service;
    private WechatClient client;

    @BeforeEach
    void setup() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI()
                        + new String(
                                exchange.getRequestBody().readAllBytes(),
                                StandardCharsets.UTF_8));
                var body = responses.poll();
                if (body == null) {
                    exchange.sendResponseHeaders(503, -1);
                    return;
                }
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();

        service = new WechatService(endpoint(), Duration.ofSeconds(2), Duration.ofSeconds(2));
        client = service.client(credential);
    }

    @AfterEach
    void close() {
        service.close();
        server.stop(0);
    }

    @Test
    void exchangesEncodedLoginCodeWithoutExposingSessionKeys() {
        reply("""
                {"openid":"visitor","unionid":"shared","session_key":"private"}
                """);
        var identity = client.login("a&b");
        assertEquals("visitor", identity.openId());
        assertEquals("shared", identity.unionId());
        assertEquals("GET /sns/jscode2session?appid=demo&secret=sample%2Bsecret"
                + "&js_code=a%26b&grant_type=authorization_code", requests.remove());
        assertFalse(identity.toString().contains("visitor"));
        assertFalse(credential.toString().contains("secret"));

        reply("{\"openid\":\"visitor\"}");
        assertNull(client.login("other").unionId());
    }

    @Test
    void reportsOnlySafeErrorsAndNeverReplaysLoginCodes() {
        reply("{\"errcode\":40029,\"errmsg\":\"private\"}");
        var failure = assertThrows(WechatException.class, () -> client.login("private"));
        assertEquals(40029, failure.code());
        assertFalse(failure.toString().contains("private"));
        assertEquals(1, requests.size());

        for (var invalid : new String[]{"", "private", "{}", "{\"openid\":123}"}) {
            reply(invalid);
            var error = assertThrows(WechatException.class, () -> client.login("private"));
            assertEquals(Failure.PROTOCOL, error.failure());
            assertNull(error.getCause());
        }

        assertEquals(Failure.TRANSPORT,
                assertThrows(WechatException.class, () -> client.login("private")).failure());
    }

    @Test
    void rejectsEmptyCodesBeforeSending() {
        assertThrows(IllegalArgumentException.class, () -> client.login(" "));
        assertTrue(requests.isEmpty());
    }

    @Test
    void verifiesEachSecretWithoutForcingRefresh() {
        reply("""
                {"access_token":"token","expires_in":7200}
                """);
        service.verify(credential);
        assertTrue(requests.remove().contains("\"force_refresh\":false"));

        reply("""
                {"errcode":40125}
                """);
        assertEquals(40125,
                assertThrows(WechatException.class,
                        () -> service.verify(credential)).code());
        assertTrue(requests.remove().startsWith("POST /cgi-bin/stable_token"));
    }

    @Test
    void acceptsShortRemainingLifetimesButRejectsExpiredTokens() {
        reply("{\"access_token\":\"short\",\"expires_in\":30}");
        service.verify(credential);

        reply("{\"access_token\":\"expired\",\"expires_in\":0}");
        assertEquals(Failure.PROTOCOL,
                assertThrows(WechatException.class, () -> service.verify(credential))
                        .failure());
    }

    @Test
    void validatesPhoneWatermarkAndSharesTokensAcrossClients() {
        replyToken("first");
        reply("""
                {"phone_info":{"phoneNumber":"+8612345","purePhoneNumber":"12345",
                "countryCode":"86","watermark":{"appid":"demo"}}}
                """);
        var phone = client.phoneNumber("code");
        assertEquals("12345", phone.purePhoneNumber());
        assertEquals("86", phone.countryCode());
        assertFalse(phone.toString().contains("12345"));

        reply("""
                {"phone_info":{"phoneNumber":"+8612345","purePhoneNumber":"12345",
                "countryCode":"86","watermark":{"appid":"different"}}}
                """);
        var other = service.client(credential);
        assertEquals(Failure.PROTOCOL,
                assertThrows(WechatException.class, () -> other.phoneNumber("another"))
                        .failure());
        assertEquals(3, requests.size());
        requests.remove();
        assertTrue(requests.remove()
                .startsWith("POST /wxa/business/getuserphonenumber?access_token=first"));
        assertTrue(requests.remove().contains("access_token=first"));
    }

    @Test
    void refreshesForExplicitTokenRejectionAndReadsBinaryCode() {
        var options = new WechatClient.CodeOptions(
                "invite",
                "pages/home",
                false,
                WechatClient.Environment.TRIAL);
        replyToken("first");
        reply("{\"errcode\":42001}");
        replyToken("second");
        byte[] image = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 1, 2};
        responses.add(image);
        assertArrayEquals(image, client.unlimitedQRCode(options));

        assertTrue(requests.remove().contains("\"force_refresh\":false"));
        assertTrue(requests.remove().contains("access_token=first"));
        assertTrue(requests.remove().contains("\"force_refresh\":false"));
        String retry = requests.remove();
        assertTrue(retry.startsWith("POST /wxa/getwxacodeunlimit?access_token=second"));
        assertTrue(retry.contains("\"env_version\":\"trial\""));
        assertTrue(retry.contains("\"check_path\":false"));

        reply("{}");
        assertEquals(Failure.PROTOCOL,
                assertThrows(WechatException.class, () -> client.unlimitedQRCode(options))
                        .failure());
    }

    private void replyToken(String value) {
        reply("{\"access_token\":\"" + value + "\",\"expires_in\":7200}");
    }

    private URI endpoint() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    private void reply(String body) {
        responses.add(body.getBytes(StandardCharsets.UTF_8));
    }
}
