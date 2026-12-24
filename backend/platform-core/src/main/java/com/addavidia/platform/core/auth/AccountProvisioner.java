package com.addavidia.platform.core.auth;

import java.nio.file.Path;

import com.addavidia.platform.core.error.InvalidInputException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public final class AccountProvisioner {
    private static final Logger log = LoggerFactory.getLogger(AccountProvisioner.class);

    private static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_PASSWORD_LENGTH = 128;

    private final UserRepository users;
    private final TenantRepository tenants;
    private final PasswordEncoder encoder;

    AccountProvisioner(
            UserRepository users,
            TenantRepository tenants,
            PasswordEncoder encoder) {
        this.users = users;
        this.tenants = tenants;
        this.encoder = encoder;
    }

    public static void seedBusinessAdmin(JdbcClient jdbc, long bizId, long namespaceId) {
        var encoder = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
        var accounts = new AccountProvisioner(
                new UserRepository(jdbc),
                new TenantRepository(jdbc),
                encoder);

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
        long userId = createAccount(namespaceId, username, password, null);
        users.grantRole(userId, PlatformRole.BIZ_ADMIN);
    }

    void createTenantAdmin(
            long namespaceId,
            long tenantId,
            String username,
            String password,
            Long administratorId) {
        if (administratorId != null) {
            if (username != null || password != null) {
                throw new InvalidInputException();
            }
            tenants.appoint(namespaceId, tenantId, administratorId);
            return;
        }
        long userId = createAccount(namespaceId, username, password, tenantId);
        long memberId = tenants.insertMember(namespaceId, tenantId, userId);
        tenants.grantRole(memberId, TenantPlatformRole.TENANT_ADMIN);
    }

    long createAccount(long namespaceId, String username, String password, Long ownerTenantId) {
        if (username == null || !username.matches("[a-zA-Z0-9_.-]{1,64}")) {
            throw new InvalidInputException();
        }
        return users.insertAccount(namespaceId,
                username,
                validateAndHash(password, encoder),
                ownerTenantId);
    }

    static String validateAndHash(String password, PasswordEncoder encoder) {
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD_LENGTH
                || password.length() > MAX_PASSWORD_LENGTH) {
            throw new InvalidInputException();
        }
        return encoder.encode(password);
    }
}
