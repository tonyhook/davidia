package cc.tonyhook.davidia.core.auth;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public final class AccountProvisioner {
    private static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_PASSWORD_LENGTH = 128;

    private final UserRepository users;
    private final PasswordEncoder encoder;

    AccountProvisioner(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    public void createBusinessAdmin(long namespaceId, String username, String password) {
        if (!users.isPrimaryNamespace(namespaceId)) {
            throw new IllegalArgumentException(
                    "A business administrator requires the primary namespace");
        }

        long userId = createAccount(namespaceId, username, password, null);
        users.grantRole(userId, PlatformRole.BIZ_ADMIN);
    }

    public long createBusinessAccount(long namespaceId, String username, String password) {
        return createAccount(namespaceId, username, password, null);
    }

    public long createTenantAccount(
            long namespaceId,
            long tenantId,
            String username,
            String password) {
        return createAccount(namespaceId, username, password, tenantId);
    }

    private long createAccount(
            long namespaceId,
            String username,
            String password,
            Long ownerTenantId) {
        require(username != null && username.matches("[a-zA-Z0-9_.-]{1,64}"));

        return users.insertAccount(namespaceId,
                username,
                validateAndHash(password, encoder),
                ownerTenantId);
    }

    static String validateAndHash(String password, PasswordEncoder encoder) {
        require(password != null && !password.isBlank()
                && password.length() >= MIN_PASSWORD_LENGTH
                && password.length() <= MAX_PASSWORD_LENGTH);

        return encoder.encode(password);
    }
}
