package com.addavidia.platform.core.wechat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import com.addavidia.platform.core.error.InvalidInputException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class WechatApiTest {
    @Test
    void verifiesWithoutForcingRefreshAndDistinguishesProviderErrors() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var response = new AtomicReference<>("{\"access_token\":\"example\"}");
        var request = new AtomicReference<String>();

        server.createContext("/sns/jscode2session", exchange -> {
            try (exchange) {
                request.set(exchange.getRequestURI().getRawQuery());
                byte[] bytes = response.get().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });

        server.createContext("/", exchange -> {
            try (exchange) {
                request.set(new String(
                        exchange.getRequestBody().readAllBytes(),
                        StandardCharsets.UTF_8));
                byte[] bytes = response.get().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });

        server.start();
        try (var api = new WechatApi(
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()))) {
            api.verify("wx123", "test");
            var body = new JsonMapper().readTree(request.get());
            assertEquals("wx123", body.path("appid").asString());
            assertEquals("test", body.path("secret").asString());
            assertFalse(body.path("force_refresh").asBoolean(true));

            response.set("{\"errcode\":40125}");
            assertThrows(InvalidInputException.class, () -> api.verify("wx123", "test"));

            response.set("{\"errcode\":40164}");
            assertThrows(WechatApi.IpDenied.class, () -> api.verify("wx123", "test"));

            response.set("{}");
            assertThrows(WechatApi.Unavailable.class, () -> api.verify("wx123", "test"));

            response.set("{\"openid\":\"open\",\"session_key\":\"ignored\"}");
            assertEquals(new WechatApi.Identity("open", null),
                    api.exchange("wx123", "a+b", "a&b"));
            assertEquals("appid=wx123&secret=a%2Bb&js_code=a%26b&grant_type=authorization_code",
                    request.get());

            response.set("{\"errcode\":40029}");
            assertThrows(InvalidInputException.class,
                    () -> api.exchange("wx123", "test", "expired"));

            response.set("not json");
            assertThrows(WechatApi.Unavailable.class, () -> api.verify("wx123", "test"));
        } finally {
            server.stop(0);
        }
    }
}
