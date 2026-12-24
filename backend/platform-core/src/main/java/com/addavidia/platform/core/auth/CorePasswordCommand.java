package com.addavidia.platform.core.auth;

import java.io.Console;
import java.util.Arrays;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

public final class CorePasswordCommand {
    private CorePasswordCommand() {
    }

    public static void run(DataSource db, Console console, String username) {
        char[] first = console.readPassword("New password: ");
        if (first == null) {
            return;
        }
        char[] second = null;
        try {
            second = console.readPassword("Confirm password: ");
            if (!Arrays.equals(first, second)) {
                throw new IllegalArgumentException("Passwords do not match");
            }
            var encoder = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
            var users = new UserRepository(JdbcClient.create(db));
            if (!users.recoverCoreAdmin(username,
                    AccountProvisioner.validateAndHash(new String(first), encoder))) {
                throw new IllegalArgumentException("Core administrator not found");
            }
            console.printf("Password reset successfully.%n");
        } finally {
            Arrays.fill(first, '\0');
            if (second != null) {
                Arrays.fill(second, '\0');
            }
        }
    }
}
