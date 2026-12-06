package com.placement.service;

import com.placement.exception.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Authenticated AES-256-GCM encryption helper for SMS outbox payloads so OTP material
 * is never persisted in plaintext.
 */
@Component
public class SmsPayloadEncryptor {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final String VERSION_PREFIX = "v1:";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Value("${app.otp.outbox-encryption-secret:}")
    private String dedicatedSecret = "";

    @Value("${app.otp.hash-secret:}")
    private String fallbackOtpHashSecret = "";

    public String encrypt(String plaintext) {
        if (plaintext == null) {
            throw new IllegalArgumentException("Payload must not be null");
        }
        SecretKey key = deriveKey();
        byte[] iv = new byte[IV_LENGTH_BYTES];
        SECURE_RANDOM.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherBytes = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[IV_LENGTH_BYTES + cipherBytes.length];
            System.arraycopy(iv, 0, combined, 0, IV_LENGTH_BYTES);
            System.arraycopy(cipherBytes, 0, combined, IV_LENGTH_BYTES, cipherBytes.length);
            return VERSION_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to encrypt SMS outbox payload", ex);
        }
    }

    public String decrypt(String ciphertext) {
        if (ciphertext == null || !ciphertext.startsWith(VERSION_PREFIX)) {
            throw new IllegalStateException("Unsupported SMS outbox payload format");
        }
        SecretKey key = deriveKey();
        try {
            byte[] combined = Base64.getDecoder().decode(ciphertext.substring(VERSION_PREFIX.length()));
            if (combined.length <= IV_LENGTH_BYTES) {
                throw new IllegalStateException("Corrupted SMS outbox payload");
            }
            byte[] iv = new byte[IV_LENGTH_BYTES];
            byte[] cipherBytes = new byte[combined.length - IV_LENGTH_BYTES];
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH_BYTES);
            System.arraycopy(combined, IV_LENGTH_BYTES, cipherBytes, 0, cipherBytes.length);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plainBytes = cipher.doFinal(cipherBytes);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Failed to decrypt SMS outbox payload", ex);
        }
    }

    private SecretKey deriveKey() {
        String raw = (dedicatedSecret != null && !dedicatedSecret.isBlank())
                ? dedicatedSecret.trim()
                : (fallbackOtpHashSecret != null ? fallbackOtpHashSecret.trim() : "");
        if (raw.isEmpty()) {
            throw new ServiceUnavailableException("Mobile OTP service is currently unavailable.");
        }
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha256.digest(("sms-outbox-aes-256-gcm:" + raw).getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable for key derivation", ex);
        }
    }
}
