package com.addavidia.platform.core.wechat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import com.addavidia.platform.core.error.InvalidInputException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class WechatApi {
    private static final Duration TIMEOUT = Duration.ofSeconds(8);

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

        try (var client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()) {
            var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != HttpStatus.OK.value()) {
                throw new Unavailable();
            }
            var result = json.readTree(response.body());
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
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Unavailable();
        } catch (IOException | JacksonException e) {
            throw new Unavailable();
        }
    }

    public static class Unavailable extends RuntimeException {
    }

    public static class IpDenied extends RuntimeException {
    }
}
