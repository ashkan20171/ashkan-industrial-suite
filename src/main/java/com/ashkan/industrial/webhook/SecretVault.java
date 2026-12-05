package com.ashkan.industrial.webhook;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

/** Local encrypted-at-rest secret vault for outbound webhook signing material. */
public final class SecretVault {
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final Path keyPath;

    public record Ciphertext(String value, String iv) {}

    public SecretVault() {
        keyPath = Path.of(System.getProperty("user.home"), ".ashkan-industrial-suite", "webhook.key");
    }

    public Ciphertext encrypt(String plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(loadOrCreateKey(), "AES"), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return new Ciphertext(Base64.getEncoder().encodeToString(encrypted), Base64.getEncoder().encodeToString(iv));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to encrypt webhook secret", e);
        }
    }

    public String decrypt(String ciphertext, String iv) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(loadOrCreateKey(), "AES"), new GCMParameterSpec(TAG_BITS, Base64.getDecoder().decode(iv)));
            return new String(cipher.doFinal(Base64.getDecoder().decode(ciphertext)), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to decrypt webhook secret", e);
        }
    }

    private byte[] loadOrCreateKey() throws Exception {
        if (Files.exists(keyPath)) return Base64.getDecoder().decode(Files.readString(keyPath, StandardCharsets.UTF_8).trim());
        Files.createDirectories(keyPath.getParent());
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(KEY_BYTES * 8, RANDOM);
        byte[] key = generator.generateKey().getEncoded();
        Files.writeString(keyPath, Base64.getEncoder().encodeToString(key), StandardCharsets.UTF_8);
        try { Files.setAttribute(keyPath, "dos:hidden", true); } catch (Exception ignored) {}
        return key;
    }
}
