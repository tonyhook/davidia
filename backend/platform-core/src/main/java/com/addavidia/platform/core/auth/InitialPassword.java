package com.addavidia.platform.core.auth;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;

final class InitialPassword {
    private InitialPassword() {
    }

    static String generate() {
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static Path save(Path folder, String password) {
        try {
            Path directory = Files.createDirectories(folder.toAbsolutePath());
            Path file = directory.resolve("initial_admin_password");
            var permissions = PosixFilePermissions
                    .asFileAttribute(PosixFilePermissions.fromString("rw-------"));
            Path temporary = Files
                    .createTempFile(directory, ".initial_admin_password-", ".tmp", permissions);

            try {
                Files.writeString(temporary, password);
                return Files.move(temporary,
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
