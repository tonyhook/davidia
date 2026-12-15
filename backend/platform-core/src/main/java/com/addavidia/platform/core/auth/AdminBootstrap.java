package com.addavidia.platform.core.auth;

import java.nio.file.Path;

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
            String password = generate ? InitialPassword.generate() : initialPassword;
            users.updatePasswordHash(pending.get(), encoder.encode(password));
            return generate ? InitialPassword.save(Path.of("conf"), password) : null;
        });

        if (passwordFile != null) {
            log.info("Initial password for global administrator admin is in {}", passwordFile);
        }
    }
}
