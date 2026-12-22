package com.addavidia.platform.core.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.error.StaleVersionException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class TenantAppTest {
    @Test
    void confinesChangesAndRevokesOnlyOnDisable() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = JdbcClient.create(db);
        jdbc.sql("CREATE TABLE iam_namespace(id BIGINT PRIMARY KEY,biz_id BIGINT)").update();
        jdbc.sql("CREATE TABLE tenant_info(id BIGINT PRIMARY KEY,namespace_id BIGINT)")
                .update();
        jdbc.sql("INSERT INTO iam_namespace VALUES (11,1)").update();
        jdbc.sql("INSERT INTO tenant_info VALUES (10,11),(20,11)").update();
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V9__tenant_applications.sql"))
                .execute(db);

        var apps = new TenantAppRepository(jdbc);
        var service = new TenantAppService(apps);
        var scope = new TenantScope(1, 10);
        var other = new TenantScope(1, 20);
        var app = service.create(scope, new TenantApp.Create(" Music "));
        assertEquals(app, service.get(scope, app.id()));
        assertThrows(ResourceNotFoundException.class, () -> service.get(other, app.id()));
        assertEquals(new TenantApp(app.id(), "Music", true, 0, 0), app);
        assertThrows(InvalidInputException.class,
                () -> service.create(scope, new TenantApp.Create(" ")));
        assertThrows(ResourceNotFoundException.class,
                () -> service.create(new TenantScope(2, 10), new TenantApp.Create("A")));
        assertThrows(ResourceNotFoundException.class,
                () -> service.update(other, app.id(), new TenantApp.Edit("A", false, 0L)));
        assertEquals(0, service.list(other).size());

        assertThrows(InvalidInputException.class,
                () -> service.update(scope, app.id(), new TenantApp.Edit("New", false, null)));
        var disabled = service.update(scope,
                app.id(),
                new TenantApp.Edit("New", false, app.version()));
        assertEquals(1, disabled.version());
        assertThrows(StaleVersionException.class,
                () -> service.update(scope,
                        app.id(),
                        new TenantApp.Edit("Renamed", app.enabled(), app.version())));
        assertEquals(disabled, service.list(scope).getFirst());

        var saved = service.update(scope,
                app.id(),
                new TenantApp.Edit("New", false, disabled.version()));
        var restored = service.update(scope,
                app.id(),
                new TenantApp.Edit("New", true, saved.version()));
        assertEquals(3, restored.version());
        assertEquals(1,
                jdbc.sql("SELECT session_version FROM tenant_app")
                        .query(Integer.class)
                        .single());
    }
}
