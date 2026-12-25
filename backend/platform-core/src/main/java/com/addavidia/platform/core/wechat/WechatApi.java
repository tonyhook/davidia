package com.addavidia.platform.core.wechat;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import com.addavidia.platform.core.error.InvalidInputException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class WechatApi implements AutoCloseable {
    private static final Duration TIMEOUT = Duration.ofSeconds(8);

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final JsonMapper json = new JsonMapper();
    private final URI endpoint;

    public WechatApi() {
        this(URI.create("https://api.weixin.qq.com/cgi-bin/stable_token"));
    }

    WechatApi(URI endpoint) {
        this.endpoint = endpoint;
    }

    public void verify(String appId, String secret) {
        if (appId == null || !appId.matches("[a-zA-Z0-9_-]{1,64}") || secret == null
                || !secret.matches("[!-~]{1,256}")) {
            throw new InvalidInputException();
        }

        var body = json.writeValueAsBytes(Map.of("grant_type",
                "client_credential",
                "appid",
                appId,
                "secret",
                secret,
                "force_refresh",
                false));
        var request = HttpRequest.newBuilder(endpoint)
                .timeout(TIMEOUT)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        var result = send(request);
        int code = result.path("errcode").asInt(0);
        if (code == 40013 || code == 40125 || code == 40001) {
            throw new InvalidInputException();
        }
        if (code == 40164) {
            throw new IpDenied();
        }
        if (code != 0 || result.path("access_token").asString("").isBlank()) {
            throw new Unavailable();
        }
    }

    public record Identity(String openId, String unionId) {
        @Override
        public String toString() {
            return "WechatIdentity";
        }
    }

    public Identity exchange(String appId, String secret, String code) {
        if (code == null || code.isBlank() || code.length() > 512) {
            throw new InvalidInputException();
        }

        URI uri = endpoint.resolve(
                "/sns/jscode2session?appid=" + URLEncoder.encode(appId, StandardCharsets.UTF_8)
                        + "&secret=" + URLEncoder.encode(secret, StandardCharsets.UTF_8)
                        + "&js_code=" + URLEncoder.encode(code, StandardCharsets.UTF_8)
                        + "&grant_type=authorization_code");

        var result = send(HttpRequest.newBuilder(uri).timeout(TIMEOUT).GET().build());
        int error = result.path("errcode").asInt(0);
        if (error == 40029 || error == 40163) {
            throw new InvalidInputException();
        }

        var openId = result.path("openid");
        if (error != 0 || !openId.isString() || openId.asString().isBlank()) {
            throw new Unavailable();
        }

        return new Identity(openId.asString(), result.path("unionid").asString(null));
    }

    private JsonNode send(HttpRequest request) {
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != HttpStatus.OK.value()) {
                throw new Unavailable();
            }

            return json.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Unavailable();
        } catch (IOException | JacksonException e) {
            throw new Unavailable();
        }
    }

    @Override
    public void close() {
        client.close();
    }

    public static class Unavailable extends RuntimeException {
    }

    public static class IpDenied extends RuntimeException {
    }
}
