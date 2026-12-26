package cc.tonyhook.davidia.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class AdminBootstrapTest {
    @Test
    void initializesOnlyTheCoreAccountOnce() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = JdbcClient.create(db);

        jdbc.sql("CREATE TABLE iam_namespace(id BIGINT, biz_id BIGINT)").update();
        jdbc.sql(
                """
                        CREATE TABLE iam_user(id BIGINT, namespace_id BIGINT, username VARCHAR,
                            password_hash VARCHAR, session_version BIGINT)
                        """)
                .update();
        jdbc.sql("CREATE TABLE platform_role_grant(user_id BIGINT, role_code VARCHAR)")
                .update();

        jdbc.sql("INSERT INTO iam_namespace VALUES (1,NULL),(2,1)").update();
        jdbc.sql("INSERT INTO iam_user VALUES (1,1,'admin',NULL,7),(2,2,'admin',NULL,0)")
                .update();
        jdbc.sql("INSERT INTO platform_role_grant VALUES (1,'GLOBAL_ADMIN'),(2,'GLOBAL_ADMIN')")
                .update();

        var users = new UserRepository(jdbc);
        var encoder = new PasswordConfiguration().passwordEncoder();
        var tx = new TransactionTemplate(new JdbcTransactionManager(db));

        new AdminBootstrap(users, encoder, tx, "first").run(null);
        new AdminBootstrap(users, encoder, tx, "second").run(null);

        assertEquals(8L,
                jdbc.sql("SELECT session_version FROM iam_user WHERE id=1")
                        .query(Long.class)
                        .single());
        assertTrue(encoder.matches("first",
                jdbc.sql("SELECT password_hash FROM iam_user WHERE id=1")
                        .query(String.class)
                        .single()));
        assertTrue(jdbc.sql("SELECT password_hash IS NULL FROM iam_user WHERE id=2")
                .query(Boolean.class)
                .single());
    }
}
