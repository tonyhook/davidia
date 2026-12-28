package cc.tonyhook.davidia.wechat;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import cc.tonyhook.davidia.wechat.WechatException.Failure;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class WechatService implements AutoCloseable {
    private static final byte[] PNG = {(byte) 0x89, 80, 78, 71, 13, 10, 26, 10};
    private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
    private static final int MAX_LOGIN_CODE_LENGTH = 512;
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(8);
    private static final int REFRESH_MARGIN_SECONDS = 60;

    private final URI endpoint;
    private final Duration timeout;
    private final HttpClient http;
    private final JsonMapper json = new JsonMapper();
    private final AccessTokens tokens = new AccessTokens(Clock.systemUTC(), this::fetchToken);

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

    /** Registration and rotation must check the supplied secret even on a cache hit. */
    public void verify(WechatCredential credential) {
        fetchToken(credential);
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

    WechatClient.PhoneNumber phoneNumber(WechatCredential credential, String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Missing phone authorization code");
        }

        var result = tokens.use(credential,
                token -> response(post(
                        "/wxa/business/getuserphonenumber?access_token=" + encode(token),
                        Map.of("code", code))));

        var info = result.path("phone_info");
        if (!credential.appId().equals(required(info.path("watermark"), "appid"))) {
            throw new WechatException(Failure.PROTOCOL);
        }

        return new WechatClient.PhoneNumber(
                required(info, "phoneNumber"),
                required(info, "purePhoneNumber"),
                required(info, "countryCode"));
    }

    byte[] unlimitedQRCode(WechatCredential credential, WechatClient.CodeOptions options) {
        var body = Map.of("scene",
                options.scene(),
                "page",
                options.page(),
                "check_path",
                options.checkPath(),
                "env_version",
                options.environment().name().toLowerCase(Locale.ROOT));

        return tokens.use(credential, token -> {
            byte[] bytes = post("/wxa/getwxacodeunlimit?access_token=" + encode(token), body);
            if (startsWith(bytes, PNG) || startsWith(bytes, JPEG)) {
                return bytes;
            }

            // WeChat can return a JSON error instead of an image with the same HTTP status.
            response(bytes);
            throw new WechatException(Failure.PROTOCOL);
        });
    }

    private static boolean startsWith(byte[] bytes, byte[] signature) {
        return bytes.length > signature.length
                && Arrays.equals(bytes, 0, signature.length, signature, 0, signature.length);
    }

    private AccessTokens.Token fetchToken(WechatCredential credential) {
        Instant start = Instant.now();
        var result = response(post("/cgi-bin/stable_token",
                Map.of(
                        "grant_type",
                        "client_credential",
                        "appid",
                        credential.appId(),
                        "secret",
                        credential.secret(),
                        "force_refresh",
                        false)));

        var lifetime = result.path("expires_in");
        if (!lifetime.isIntegralNumber() || !lifetime.canConvertToInt()
                || lifetime.intValue() <= 0) {
            throw new WechatException(Failure.PROTOCOL);
        }

        int seconds = lifetime.intValue();
        int margin = Math.min(REFRESH_MARGIN_SECONDS, seconds / 2);
        return new AccessTokens.Token(
                required(result, "access_token"),
                start.plusSeconds(seconds - margin));
    }

    private byte[] post(String path, Object body) {
        var request = HttpRequest.newBuilder(endpoint.resolve(path))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)))
                .build();
        return send(request);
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
