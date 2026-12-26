package cc.tonyhook.davidia.core.branding;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.branding.Artwork.Asset;
import cc.tonyhook.davidia.core.branding.Artwork.Kind;
import cc.tonyhook.davidia.core.entry.EntryFixtures;
import javax.imageio.ImageIO;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.event.TransactionalEventListenerFactory;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.ServletWebRequest;

class BrandingTest {
    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class Security {
    }

    private JdbcClient jdbc;
    private TransactionTemplate tx;
    private BrandingController controller;

    @BeforeEach
    void setup() throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = JdbcClient.create(db);
        tx = new TransactionTemplate(new JdbcTransactionManager(db));

        jdbc.sql(
                "CREATE TABLE biz_domain(id BIGINT PRIMARY KEY,enabled BOOLEAN,name VARCHAR,description VARCHAR,plugin_slug VARCHAR)")
                .update();
        EntryFixtures.seedEntries(jdbc, "ost.test", "bagua.test");
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V2__entry_visual_asset.sql"),
                new ClassPathResource("db/migration/core/V4__business_visual_job.sql"))
                .execute(db);

        jdbc.sql("""
                INSERT INTO biz_domain VALUES
                  (1,TRUE,'OST','film music','ost'),
                  (2,TRUE,'Bagua','','bagua')
                """).update();

        try (var connection = db.getConnection()) {
            ArtworkSeed.insert(connection, 1, "branding");
        }

        var service = new BrandingService(
                EntryFixtures.resolver(jdbc, "core.test", "ost", "bagua"),
                new BrandingRepository(jdbc));
        controller = new BrandingController(service);
    }

    @Test
    void rejectsAssetsWithoutAnEntry() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.sql("""
                INSERT INTO entry_visual_asset
                SELECT 999, kind, digest, content_length, content FROM entry_visual_asset
                WHERE entry_id = 1 AND kind = 'LOGIN'
                """).update());
    }

    @Test
    void missingCoreAssetDoesNotFallBackToTheClasspath() {
        jdbc.sql("DELETE FROM entry_visual_asset WHERE entry_id=1 AND kind='LOGIN'").update();
        assertEquals(HttpStatus.NOT_FOUND,
                get("core.test", "/branding/login.jpg", null).getStatusCode());
    }

    @Test
    void servesCoreAssetsOnlyForEnabledBusinessesWithoutTheirOwnArtwork() {
        for (String path : new String[]{"/branding/login.jpg", "/favicon.ico", "/favicon.png",
                "/apple-touch-icon.png", "/branding/icon-192.png", "/branding/icon-512.png"}) {
            var core = get("core.test", path, null);
            var fallback = get("bagua.test", path, null);

            assertEquals(HttpStatus.OK, fallback.getStatusCode());
            assertArrayEquals(core.getBody(), fallback.getBody());
            assertPublicDayCache(core);
            assertEquals("no-cache", fallback.getHeaders().getCacheControl());
            assertEquals(core.getHeaders().getETag(), fallback.getHeaders().getETag());

            var validated = get("bagua.test", path, fallback.getHeaders().getETag());
            assertEquals(HttpStatus.NOT_MODIFIED, validated.getStatusCode());
            assertEquals("no-cache", validated.getHeaders().getCacheControl());
        }

        jdbc.sql("UPDATE biz_domain SET enabled=FALSE WHERE id=2").update();
        assertEquals(HttpStatus.NOT_FOUND,
                get("bagua.test", "/favicon.ico", null).getStatusCode());
    }

    @Test
    void servesTheCurrentDomainsIllustrationAtAFixedUrl() {
        var asset = new Asset(new byte[]{1, 2, 3});
        jdbc.sql("INSERT INTO entry_visual_asset VALUES(2,'LOGIN',?,3,?)")
                .param(asset.digest())
                .param(asset.bytes())
                .update();

        var response = get("ost.test", "/branding/login.jpg", null);
        assertArrayEquals(asset.bytes(), response.getBody());
        assertPublicDayCache(response);
        assertArrayEquals(get("core.test", "/branding/login.jpg", null).getBody(),
                get("bagua.test", "/branding/login.jpg", null).getBody());
    }

    @Test
    void headAndCacheHitsDoNotReadImageContent() {
        var asset = new Asset(new byte[]{1, 2, 3});
        jdbc.sql("INSERT INTO entry_visual_asset VALUES(2,'LOGIN',?,3,?)")
                .param(asset.digest())
                .param(asset.bytes())
                .update();
        jdbc.sql("ALTER TABLE entry_visual_asset DROP COLUMN content").update();

        var request = new MockHttpServletRequest(HttpMethod.HEAD.name(), "/branding/login.jpg");
        request.setServerName("ost.test");
        request.setServletPath("/branding/login.jpg");
        var head = controller.asset(request,
                new ServletWebRequest(request, new MockHttpServletResponse()));

        assertEquals(HttpStatus.OK, head.getStatusCode());
        assertEquals(3, head.getHeaders().getContentLength());
        assertEquals(HttpStatus.NOT_MODIFIED,
                get("ost.test", "/branding/login.jpg", head.getHeaders().getETag())
                        .getStatusCode());
    }

    @Test
    void isolatesHostsAndChecksValidatorsBeforeLoadingContent() {
        var global = get("core.test", "/favicon.ico", null);
        assertEquals(HttpStatus.OK, global.getStatusCode());
        assertNotNull(global.getHeaders().getETag());

        byte[] bytes = {1, 2, 3};
        var asset = new Asset(bytes);
        jdbc.sql("INSERT INTO entry_visual_asset VALUES(2,'FAVICON',?,3,?)")
                .param(asset.digest())
                .param(bytes)
                .update();

        var first = get("OST.TEST.", "/favicon.ico", global.getHeaders().getETag());
        assertArrayEquals(bytes, first.getBody());
        assertEquals(HttpStatus.NOT_MODIFIED,
                get("ost.test", "/favicon.ico", "W/" + first.getHeaders().getETag())
                        .getStatusCode());
        assertPublicDayCache(first);

        jdbc.sql("UPDATE platform_entry SET host='new.test' WHERE host='ost.test'").update();
        for (var host : new String[]{"ost.test", "unknown.test"}) {
            var other = get(host, "/favicon.ico", first.getHeaders().getETag());
            assertEquals(HttpStatus.NOT_FOUND, other.getStatusCode());
            assertEquals("no-store", other.getHeaders().getCacheControl());
        }
        assertArrayEquals(bytes, get("new.test", "/favicon.ico", null).getBody());

        jdbc.sql("UPDATE biz_domain SET enabled=FALSE").update();
        assertEquals(HttpStatus.NOT_FOUND,
                get("new.test", "/favicon.ico", null).getStatusCode());
    }

    @Test
    void normalizesMastersAndPreservesBundledJpeg() throws IOException {
        var bundled = Artwork.bundled("branding");
        var illustrationBytes = new ClassPathResource("branding/illustration.jpg")
                .getContentAsByteArray();
        assertArrayEquals(illustrationBytes, bundled.get(Artwork.Kind.LOGIN).bytes());

        var source = new java.awt.image.BufferedImage(
                600,
                400,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        var buffer = new java.io.ByteArrayOutputStream();
        ImageIO.write(source, "png", buffer);
        var iconBytes = bundled.get(Artwork.Kind.LARGE).bytes();

        var assets = Artwork.prepare(buffer.toByteArray(), iconBytes);

        for (var kind : new Artwork.Kind[]{Artwork.Kind.LOGIN, Artwork.Kind.MASTER}) {
            byte[] data = assets.get(kind).bytes();
            try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
                var reader = ImageIO.getImageReaders(input).next();
                try {
                    reader.setInput(input);
                    String expected = kind == Artwork.Kind.LOGIN ? "JPEG" : "PNG";
                    assertEquals(expected,
                            reader.getFormatName().toUpperCase(java.util.Locale.ROOT));
                    assertEquals(1024, reader.getWidth(0));
                    assertEquals(1024, reader.getHeight(0));
                } finally {
                    reader.dispose();
                }
            }
        }

        assertThrows(IOException.class,
                () -> Artwork.prepare(illustrationBytes, buffer.toByteArray()));
    }

    @Test
    void producesPngSizesAndThreeEntryIco() throws Exception {
        var sizes = Map.of("/favicon.png",
                32,
                "/apple-touch-icon.png",
                180,
                "/branding/icon-192.png",
                192,
                "/branding/icon-512.png",
                512);

        for (var entry : sizes.entrySet()) {
            var image = ImageIO.read(
                    new ByteArrayInputStream(get("core.test", entry.getKey(), null).getBody()));
            assertEquals(entry.getValue(), image.getWidth());
            assertEquals(entry.getValue(), image.getHeight());
        }

        var ico = ByteBuffer.wrap(get("core.test", "/favicon.ico", null).getBody())
                .order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(1, ico.getShort(2));
        assertEquals(3, ico.getShort(4));

        for (int index = 0; index < 3; index++) {
            int offset = 6 + index * 16;
            int size = 16 * (index + 1);
            assertEquals(size, ico.get(offset));

            var png = new ByteArrayInputStream(
                    ico.array(),
                    ico.getInt(offset + 12),
                    ico.getInt(offset + 8));
            assertEquals(size, ImageIO.read(png).getWidth());
        }

        assertThrows(IOException.class, () -> Artwork.prepare(new byte[1], new byte[0]));
    }

    @Test
    void brandingAdministrationRequiresTheCoreEntryEvenWithBothRoles() {
        var accounts = new BusinessFixtures();
        try (var context = new AnnotationConfigApplicationContext()) {
            var jobs = new BrandingJobs(
                    new BrandingJobRepository(jdbc),
                    tx,
                    new GeminiGenerator("", ""));

            context.registerBean(BrandingJobs.class, () -> jobs);
            context.register(Security.class, BrandingAdminController.class);
            context.refresh();
            var api = context.getBean(BrandingAdminController.class);

            accounts.global();
            assertEquals(BrandingJob.State.EMPTY, api.status(1).state());

            accounts.businessAdminWithGlobalRole();
            assertThrows(AccessDeniedException.class, () -> api.status(1));
            assertThrows(AccessDeniedException.class, () -> api.preview(1));
            assertThrows(AccessDeniedException.class, () -> api.generate(1));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void schedulesArtworkOnlyAfterCommit() throws Exception {
        var checks = new AtomicInteger();
        var called = new CountDownLatch(1);
        var jobs = new BrandingJobs(new BrandingJobRepository(jdbc), tx, new VisualGenerator() {
            public boolean enabled() {
                checks.incrementAndGet();
                return true;
            }
            public Map<Kind, Asset> generate(String description) {
                if ("film music".equals(description)) {
                    called.countDown();
                }
                return Map.of();
            }
        });

        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(TransactionalEventListenerFactory.class);
            context.registerBean(BrandingJobs.class, () -> jobs);
            context.refresh();

            tx.executeWithoutResult(status -> {
                context.publishEvent(new BrandingRequested(1));
                status.setRollbackOnly();
            });
            assertEquals(0, checks.get());

            tx.executeWithoutResult(status -> {
                context.publishEvent(new BrandingRequested(1));
                assertEquals(0, checks.get());
            });

            assertTrue(called.await(5, TimeUnit.SECONDS));
            await(jobs, BrandingJob.State.FAILED);
        }
    }

    @Test
    void timedOutClaimCannotPublishAfterRetry() throws Exception {
        var repository = new BrandingJobRepository(jdbc);
        repository.insertJob(1, "expired", 0);

        var jobs = new BrandingJobs(repository, tx, new VisualGenerator() {
            public boolean enabled() {
                return true;
            }
            public Map<Kind, Asset> generate(String description) {
                return Map.of();
            }
        });

        assertTrue(jobs.status(1).canGenerate());

        tx.executeWithoutResult(status -> {
            repository.restartJob(1, "retry", System.currentTimeMillis());
            assertFalse(repository.finish(1, "expired", BrandingJob.State.READY));
            assertTrue(repository.finish(1, "retry", BrandingJob.State.FAILED));
        });

        assertEquals(BrandingJob.State.FAILED, jobs.status(1).state());
    }

    @Test
    void failedGenerationCanRetryButConcurrentAndPublishedOnesCannot() throws Exception {
        var attempts = new AtomicInteger();
        var release = new CountDownLatch(1);
        var jobs = new BrandingJobs(new BrandingJobRepository(jdbc), tx, new VisualGenerator() {
            public boolean enabled() {
                return true;
            }
            public Map<Kind, Asset> generate(String description) throws Exception {
                if (attempts.incrementAndGet() == 1) {
                    return Map.of(Kind.PNG, new Asset(new byte[]{1}));
                }
                if (!release.await(5, TimeUnit.SECONDS)) {
                    throw new IOException();
                }

                return Artwork.prepare(
                        new ClassPathResource("branding/illustration.jpg")
                                .getContentAsByteArray(),
                        new ClassPathResource("branding/icon.png").getContentAsByteArray());
            }
        });

        var fallback = get("ost.test", "/branding/login.jpg", null);
        assertEquals(HttpStatus.OK, fallback.getStatusCode());

        assertEquals(BrandingJob.State.EMPTY, jobs.status(1).state());
        assertTrue(jobs.status(1).canGenerate());
        assertThrows(ResourceNotFoundException.class, () -> jobs.preview(1));
        assertFalse(jobs.status(2).canGenerate());

        jobs.start(1);
        await(jobs, BrandingJob.State.FAILED);
        assertEquals(0,
                jdbc.sql("SELECT COUNT(*) FROM entry_visual_asset WHERE entry_id=2")
                        .query(Integer.class)
                        .single());

        jobs.start(1);
        assertThrows(ResourceConflictException.class, () -> jobs.start(1));

        release.countDown();
        await(jobs, BrandingJob.State.READY);

        var preview = jobs.preview(1);
        assertTrue(preview.illustration().length > 0);
        assertTrue(preview.icon().length > 0);
        assertEquals(Kind.values().length,
                jdbc.sql("SELECT COUNT(*) FROM entry_visual_asset WHERE entry_id=2")
                        .query(Integer.class)
                        .single());

        jdbc.sql("UPDATE biz_domain SET description='changed' WHERE id=1").update();
        assertThrows(ResourceConflictException.class, () -> jobs.start(1));
        assertEquals(2, attempts.get());

        var published = get("ost.test", "/branding/login.jpg", null);
        assertArrayEquals(preview.illustration(), published.getBody());
        assertPublicDayCache(published);
    }

    private ResponseEntity<byte[]> get(String host, String path, String validator) {
        var request = new MockHttpServletRequest(HttpMethod.GET.name(), path);
        request.setServerName(host);
        request.setServletPath(path);
        if (validator != null) {
            request.addHeader(HttpHeaders.IF_NONE_MATCH, validator);
        }

        return controller.asset(request,
                new ServletWebRequest(request, new MockHttpServletResponse()));
    }

    private static void assertPublicDayCache(ResponseEntity<?> response) {
        var directives = response.getHeaders().getCacheControl().split(", *");
        assertEquals(Set.of("public", "max-age=86400"), Set.of(directives));
    }

    private static void await(BrandingJobs jobs, BrandingJob.State expected)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (jobs.status(1).state() == BrandingJob.State.RUNNING
                && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }

        assertEquals(expected, jobs.status(1).state());
    }
}
