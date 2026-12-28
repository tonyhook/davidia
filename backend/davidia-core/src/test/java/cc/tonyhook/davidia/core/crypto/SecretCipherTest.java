package cc.tonyhook.davidia.core.crypto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class SecretCipherTest {
    @Test
    void restoresOfflineAndRejectsSubstitution(@TempDir Path dir) throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V11__secret_key_check.sql"))
                .execute(db);
        var jdbc = JdbcClient.create(db);
        var file = dir.resolve("key");
        var cipher = new SecretCipher(jdbc, file.toString());
        assertThrows(SecretUnavailableException.class, () -> cipher.encrypt("a", "test"));
        var transaction = new TransactionTemplate(new JdbcTransactionManager(db));
        Files.writeString(file, generate());
        transaction.executeWithoutResult(status -> {
            cipher.encrypt("a", "rolled back");
            status.setRollbackOnly();
        });

        var key = generate();
        Files.writeString(file, key);
        var sealed = cipher.encrypt("a", "test");
        assertFalse(Arrays.equals(sealed, cipher.encrypt("a", "test")));

        Files.writeString(file, generate());
        assertThrows(SecretUnavailableException.class, () -> cipher.encrypt("b", "test"));
        assertThrows(SecretUnavailableException.class, () -> cipher.decrypt("a", sealed));
        var recovered = Files.writeString(dir.resolve("restored"), key);
        var restored = new SecretCipher(jdbc, recovered.toString());
        assertEquals("test", restored.decrypt("a", sealed));
        assertThrows(SecretUnavailableException.class, () -> restored.decrypt("b", sealed));
        sealed[sealed.length - 1] ^= 1;
        assertThrows(SecretUnavailableException.class, () -> restored.decrypt("a", sealed));
    }

    private String generate() {
        return Base64.getEncoder().encodeToString(new SecureRandom().generateSeed(32));
    }
}
