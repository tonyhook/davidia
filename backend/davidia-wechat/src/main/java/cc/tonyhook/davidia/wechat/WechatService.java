package cc.tonyhook.davidia.wechat;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

import cc.tonyhook.davidia.wechat.WechatException.Failure;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class WechatService implements AutoCloseable {
    private static final int MAX_LOGIN_CODE_LENGTH = 512;
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(8);

    private final URI endpoint;
    private final Duration timeout;
    private final HttpClient http;
    private final JsonMapper json = new JsonMapper();

    public WechatService() {
        this(URI.create("https://api.weixin.qq.com"), DEFAULT_TIMEOUT, DEFAULT_TIMEOUT);
    }

    public WechatService(URI endpoint, Duration connectTimeout, Duration requestTimeout) {
        if (endpoint.getHost() == null || endpoint.getUserInfo() != null
                || !("https".equals(endpoint.getScheme())
                        || "http".equals(endpoint.getScheme()))
                || !requestTimeout.isPositive()) {
            throw new IllegalArgumentException("Invalid WeChat service configuration");
        }

        this.endpoint = endpoint;
        timeout = requestTimeout;
        http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
    }

    public WechatClient client(WechatCredential credential) {
        return new WechatClient(this, Objects.requireNonNull(credential));
    }

    WechatClient.Identity login(WechatCredential credential, String code) {
        if (code == null || code.isBlank() || code.length() > MAX_LOGIN_CODE_LENGTH) {
            throw new IllegalArgumentException("Invalid login code");
        }

        URI uri = endpoint.resolve("/sns/jscode2session?appid=" + encode(credential.appId())
                + "&secret=" + encode(credential.secret()) + "&js_code=" + encode(code)
                + "&grant_type=authorization_code");
        var result = response(send(HttpRequest.newBuilder(uri).timeout(timeout).GET().build()));
        return new WechatClient.Identity(
                required(result, "openid"),
                result.path("unionid").asString(null));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private byte[] send(HttpRequest request) {
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new WechatException(Failure.TRANSPORT);
            }
            return response.body();
        } catch (HttpTimeoutException e) {
            throw new WechatException(Failure.TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WechatException(Failure.TRANSPORT);
        } catch (IOException e) {
            throw new WechatException(Failure.TRANSPORT);
        }
    }

    private JsonNode response(byte[] body) {
        try {
            var result = json.readTree(body);
            if (!result.isObject()) {
                throw new WechatException(Failure.PROTOCOL);
            }

            var error = result.get("errcode");
            if (error != null) {
                if (!error.isIntegralNumber() || !error.canConvertToInt()) {
                    throw new WechatException(Failure.PROTOCOL);
                }
                if (error.intValue() != 0) {
                    throw new WechatException(error.intValue());
                }
            }
            return result;
        } catch (JacksonException e) {
            throw new WechatException(Failure.PROTOCOL);
        }
    }

    private static String required(JsonNode result, String field) {
        var value = result.path(field);
        if (!value.isString() || value.asString().isBlank()) {
            throw new WechatException(Failure.PROTOCOL);
        }
        return value.asString();
    }

    @Override
    public void close() {
        http.close();
    }
}
