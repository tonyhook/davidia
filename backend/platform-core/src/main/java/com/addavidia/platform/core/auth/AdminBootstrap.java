package com.addavidia.platform.core.auth;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transactions;
    private final String initialPassword;

    AdminBootstrap(
            UserRepository users,
            PasswordEncoder encoder,
            TransactionTemplate transactions,
            @Value("${davidia.bootstrap.admin-password:}") String initialPassword) {
        this.users = users;
        this.encoder = encoder;
        this.transactions = transactions;
        this.initialPassword = initialPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        Path passwordFile = transactions.execute(status -> {
            var pending = users.lockUninitializedAdmin();
            if (pending.isEmpty()) {
                return null;
            }
            boolean generate = initialPassword.isEmpty();
            String password = initialPassword;
            if (generate) {
                byte[] bytes = new byte[24];
                new SecureRandom().nextBytes(bytes);
                password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            }
            users.updatePasswordHash(pending.get(), encoder.encode(password));
            return generate ? saveInitialPassword(password) : null;
        });
        if (passwordFile != null) {
            log.info("Initial password for global administrator admin is in {}", passwordFile);
        }
    }

    private static Path saveInitialPassword(String password) {
        try {
            Path directory = Files.createDirectories(Path.of("conf").toAbsolutePath());
            Path file = directory.resolve("initial_admin_password");
            var permissions = PosixFilePermissions
                    .asFileAttribute(PosixFilePermissions.fromString("rw-------"));
            Path temporary = Files
                    .createTempFile(directory, ".initial_admin_password-", ".tmp", permissions);
            try {
                Files.writeString(temporary, password);
                return Files.move(
                        temporary,
                        file,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot save initial administrator password", ex);
        }
    }
}
