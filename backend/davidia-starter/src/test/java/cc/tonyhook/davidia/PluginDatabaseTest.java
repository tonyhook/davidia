package cc.tonyhook.davidia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.metrics.JdbcPlugin;
import cc.tonyhook.davidia.notes.Note;
import cc.tonyhook.davidia.notes.Notes;
import cc.tonyhook.davidia.notes.NotesPlugin;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.BeansException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockServletConfig;
import org.springframework.mock.web.MockServletContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;

class PluginDatabaseTest {
    @TempDir
    Path directory;

    @Test
    void migratesIndependentDatabasesAndRollsBackLocalTransactions() {
        configure("notes");
        configure("metrics");
        HikariDataSource pool;
        try (var notes = start(new NotesPlugin());
                var metrics = start(new JdbcPlugin("metrics"))) {
            pool = notes.getBean(HikariDataSource.class);
            var repository = notes.getBean(Notes.class);
            var jdbc = metrics.getBean(JdbcClient.class);
            assertTrue(metrics.getBeansOfType(Notes.class).isEmpty());

            transaction(notes).executeWithoutResult(status -> {
                repository.saveAndFlush(new Note(1, "sample"));
                jdbc.sql("INSERT INTO note VALUES (1,42)").update();
                status.setRollbackOnly();
            });
            assertEquals(0, repository.count());

            repository.saveAndFlush(new Note(1, "committed"));
            assertEquals("committed", repository.findById(1L).orElseThrow().title());

            transaction(metrics).executeWithoutResult(status -> {
                jdbc.sql("DELETE FROM note").update();
                status.setRollbackOnly();
            });
            assertEquals(42, jdbc.sql("SELECT amount FROM note").query(Integer.class).single());
        }
        assertTrue(pool.isClosed());
    }

    @Test
    void retainsCommittedRowsWhenAnotherMigrationFailsAndThePluginRestarts() {
        configure("metrics");
        configure("failed");
        try (var metrics = start(new JdbcPlugin("metrics"))) {
            var jdbc = metrics.getBean(JdbcClient.class);
            jdbc.sql("INSERT INTO note VALUES (1,42)").update();
            assertThrows(BeansException.class, () -> start(new JdbcPlugin("failed")));
            assertEquals(42, jdbc.sql("SELECT amount FROM note").query(Integer.class).single());
        }
        try (var metrics = start(new JdbcPlugin("metrics"))) {
            var jdbc = metrics.getBean(JdbcClient.class);
            assertEquals(42, jdbc.sql("SELECT amount FROM note").query(Integer.class).single());
        }
    }

    private void configure(String slug) {
        try {
            // This fixture runs on the host test classpath instead of an isolated plugin loader.
            Files.writeString(directory.resolve(slug + ".yml"), """
                    spring.autoconfigure.exclude: cc.tonyhook.davidia.PlatformAutoConfiguration
                    spring.datasource.url: %s
                    spring.datasource.username: same
                    spring.flyway.enabled: true
                    spring.flyway.locations: classpath:db/migration/%s
                    spring.jpa.hibernate.ddl-auto: none
                    """.formatted(url(), slug));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private GenericWebApplicationContext start(BusinessPlugin plugin) {
        try {
            var cfg = new MockServletConfig(
                    new MockServletContext(),
                    plugin.descriptor().slug());
            var servlet = new PluginApplication().start(plugin,
                    Map.of(),
                    cfg,
                    directory.resolve(plugin.descriptor().slug() + ".yml").toUri().toString());
            return (GenericWebApplicationContext) ((DispatcherServlet) servlet)
                    .getWebApplicationContext();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static TransactionTemplate transaction(GenericWebApplicationContext context) {
        return new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    }

    private static String url() {
        return "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
    }

}
