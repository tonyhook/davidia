package com.addavidia.platform.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import com.addavidia.platform.core.auth.TenantScope;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class ExampleRecordRepositoryTest {
    @Test
    void scopesTracksAndArtistCountsToTheCurrentBusinessAndTenant() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/example/V2__example_records.sql"))
                .execute(db);
        var repository = new ExampleRecordRepository(JdbcClient.create(db));

        var studio = new TenantScope(1, 10);
        var radio = new TenantScope(1, 20);
        var other = new TenantScope(2, 10);
        var first = repository.create(studio, "Morning", "River");
        var second = repository.create(studio, "Evening", "River");
        var third = repository.create(radio, "Dawn", "River");

        assertEquals(List.of(second, first), repository.records(studio));
        assertEquals(List.of(new ExampleRecordRepository.ArtistCount("River", 2)),
                repository.report(studio));
        assertTrue(repository.records(other).isEmpty());
        assertTrue(repository.report(other).isEmpty());

        assertFalse(repository.delete(studio, third.id()));
        assertFalse(repository.delete(other, first.id()));
        assertTrue(repository.delete(studio, first.id()));
        assertEquals(List.of(second), repository.records(studio));
        assertEquals(List.of(third), repository.records(radio));
    }
}
