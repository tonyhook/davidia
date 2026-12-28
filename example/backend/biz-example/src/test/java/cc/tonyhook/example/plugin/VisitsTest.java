package cc.tonyhook.example.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class VisitsTest {
    @Test
    void scopesVisitsToOneDeploymentAndRevokesOnlyTheCurrentVisit() {
        var visits = new Visits();
        var now = Instant.now();
        String first = "Bearer " + visits.start(1, "same", now);
        String second = "Bearer " + visits.start(1, "same", now);

        assertThrows(Visits.InvalidSession.class, () -> visits.require(2, first, now));
        assertThrows(Visits.InvalidSession.class, () -> visits.end(2, first, now));

        visits.end(1, first, now);
        assertThrows(Visits.InvalidSession.class, () -> visits.require(1, first, now));
        assertEquals("same", visits.require(1, second, now).openId());
        assertThrows(Visits.InvalidSession.class,
                () -> visits.require(1, second, now.plusSeconds(1800)));
    }
}
