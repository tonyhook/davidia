package com.addavidia.platform.core.app;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import tools.jackson.databind.json.JsonMapper;

public final class AppSessions {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final JsonMapper JSON = new JsonMapper();

    private static final DefaultRedisScript<Long> CREATE = new DefaultRedisScript<>("""
            local now = tonumber(redis.call('TIME')[1])
            local ttl = tonumber(ARGV[2])
            redis.call('SET', KEYS[1], ARGV[1], 'EX', ttl)
            for i = 2, #KEYS do
                redis.call('ZREMRANGEBYSCORE', KEYS[i], '-inf', now)
                redis.call('ZADD', KEYS[i], now + ttl + 1, KEYS[1])
                if redis.call('TTL', KEYS[i]) <= ttl then
                    redis.call('EXPIRE', KEYS[i], ttl + 1)
                end
            end
            return 1
            """, Long.class);

    private static final DefaultRedisScript<Long> REVOKE = new DefaultRedisScript<>("""
            for _, key in ipairs(redis.call('ZRANGE', KEYS[1], 0, -1)) do
                redis.call('DEL', key)
            end
            return redis.call('DEL', KEYS[1])
            """, Long.class);

    private final StringRedisTemplate redis;
    private final String app;
    private final String client;
    private final String key;
    private final long ttl;
    private final Optional<AppSession> current;

    public AppSessions(
            StringRedisTemplate redis,
            AppRoute route,
            String slug,
            String token,
            long ttl) {
        this.redis = redis;
        this.ttl = ttl;

        app = prefix(slug, route.scope().appId(), route.appVersion());
        client = app + route.clientId() + ":" + route.clientVersion() + ":";
        key = token == null ? null : client + digest(token);

        current = key == null
                ? Optional.empty()
                : Optional.ofNullable(redis.opsForValue().get(key))
                        .map(value -> JSON.readValue(value, AppSession.class));
    }

    public String create(AppSession session) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        String sessionKey = client + digest(token);
        String id = identifierKey(session.identifier());
        var keys = session.subject() == null
                ? List.of(sessionKey, id)
                : List.of(sessionKey, id, subjectKey(app, session.subject()));

        redis.execute(CREATE, keys, JSON.writeValueAsString(session), Long.toString(ttl));
        return token;
    }

    public Optional<AppSession> current() {
        return current;
    }

    public void logout() {
        if (key != null) {
            redis.delete(key);
        }
    }

    public void revokeByIdentifier(String identifier) {
        redis.execute(REVOKE, List.of(identifierKey(identifier)));
    }

    public void revokeBySubject(String subject) {
        redis.execute(REVOKE, List.of(subjectKey(app, subject)));
    }

    static void revokeSubject(
            StringRedisTemplate redis,
            String slug,
            long appId,
            long version,
            String subject) {
        redis.execute(REVOKE,
                List.of(subjectKey(prefix(slug, appId, version), subject)));
    }

    private static String prefix(String slug, long appId, long version) {
        return "davidia:app:{" + slug + ":" + appId + ":" + version + "}:";
    }

    private String identifierKey(String identifier) {
        return client + "id:" + digest(identifier);
    }

    private static String subjectKey(String app, String subject) {
        return app + "subject:" + digest(subject);
    }

    private static String digest(String value) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of()
                    .formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
