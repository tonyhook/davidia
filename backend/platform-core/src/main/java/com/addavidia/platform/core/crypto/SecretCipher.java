package com.addavidia.platform.core.crypto;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SecretCipher {
    private static final byte VERSION = 1;
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();
    private final JdbcClient jdbc;
    private final String file;

    public SecretCipher(JdbcClient jdbc, @Value("${davidia.secret-key-file:}") String file) {
        this.jdbc = jdbc;
        this.file = file;
    }

    @Transactional
    public byte[] encrypt(String context, String value) {
        try {
            var key = readKey();
            verifyKey(key);
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            var cipher = cipher(Cipher.ENCRYPT_MODE, key, nonce, context);
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(1 + nonce.length + encrypted.length)
                    .put(VERSION)
                    .put(nonce)
                    .put(encrypted)
                    .array();
        } catch (GeneralSecurityException e) {
            throw new SecretUnavailableException();
        }
    }

    public String decrypt(String context, byte[] sealed) {
        if (sealed.length < 1 + NONCE_BYTES + TAG_BITS / Byte.SIZE || sealed[0] != VERSION) {
            throw new SecretUnavailableException();
        }
        var buffer = ByteBuffer.wrap(sealed);
        byte[] nonce = new byte[NONCE_BYTES];
        buffer.position(1).get(nonce);
        try {
            var cipher = cipher(Cipher.DECRYPT_MODE, readKey(), nonce, context);
            return new String(
                    cipher.doFinal(sealed, buffer.position(), buffer.remaining()),
                    StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new SecretUnavailableException();
        }
    }

    private SecretKeySpec readKey() {
        if (file.isBlank()) {
            throw new SecretUnavailableException();
        }
        try {
            byte[] key = Base64.getDecoder().decode(Files.readString(Path.of(file)).strip());
            if (key.length != KEY_BYTES) {
                throw new SecretUnavailableException();
            }
            return new SecretKeySpec(key, "AES");
        } catch (IOException | IllegalArgumentException e) {
            throw new SecretUnavailableException();
        }
    }

    private void verifyKey(SecretKeySpec key) throws GeneralSecurityException {
        byte[] fingerprint = MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
        jdbc.sql(
                "UPDATE secret_key_check SET fingerprint = ? WHERE id = 1 AND fingerprint IS NULL")
                .param(fingerprint)
                .update();
        if (jdbc.sql("SELECT COUNT(*) FROM secret_key_check WHERE id = 1 AND fingerprint = ?")
                .param(fingerprint)
                .query(Integer.class)
                .single() != 1) {
            throw new SecretUnavailableException();
        }
    }

    private static Cipher cipher(int mode, SecretKeySpec key, byte[] nonce, String context)
            throws GeneralSecurityException {
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
