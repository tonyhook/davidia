package cc.tonyhook.example.plugin;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

/** A process-local demonstration. Each sign-in starts an independent visit. */
@Service
class Visits {
    private static final Duration LIFETIME = Duration.ofMinutes(30);
    private static final String BEARER = "Bearer ";

    static final class InvalidSession extends RuntimeException {
    }

    record Visit(long deploymentId, String openId, Instant started) {
        @Override
        public String toString() {
            return "Visit[redacted]";
        }
    }

    private final Map<String, Visit> sessions = new HashMap<>();

    synchronized String start(long deploymentId, String openId, Instant now) {
        sessions.values().removeIf(visit -> expired(visit, now));
        String token = UUID.randomUUID().toString();
        sessions.put(BEARER + token, new Visit(deploymentId, openId, now));
        return token;
    }

    synchronized Visit require(long deploymentId, String authorization, Instant now) {
        Visit visit = sessions.get(authorization);
        if (visit == null || visit.deploymentId() != deploymentId || expired(visit, now)) {
            throw new InvalidSession();
        }
        return visit;
    }

    synchronized void end(long deploymentId, String authorization, Instant now) {
        require(deploymentId, authorization, now);
        sessions.remove(authorization);
    }

    private static boolean expired(Visit visit, Instant now) {
        return !now.isBefore(visit.started().plus(LIFETIME));
    }
}
