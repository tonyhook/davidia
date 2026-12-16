package com.addavidia.platform.core.auth;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public final class AccountProvisioner {
    private static final Logger log = LoggerFactory.getLogger(AccountProvisioner.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;

    AccountProvisioner(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    public static void seedBusinessAdmin(JdbcClient jdbc, long bizId, long namespaceId) {
        var encoder = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
        var accounts = new AccountProvisioner(new UserRepository(jdbc), encoder);

        var password = InitialPassword.generate();
        accounts.createBusinessAdmin(namespaceId, "admin", password);

        var file = InitialPassword.save(Path.of("conf", "biz-" + bizId), password);
        log.info("Initial password for business {} administrator admin is in {}", bizId, file);
    }

    public void createBusinessAdmin(long namespaceId, String username, String password) {
        if (!users.isPrimaryNamespace(namespaceId)) {
            throw new IllegalArgumentException(
                    "A business administrator requires the primary namespace");
        }
        long userId = users.insertAccount(namespaceId, username, encoder.encode(password));
        users.grantRole(userId, PlatformRole.BIZ_ADMIN);
    }
}
