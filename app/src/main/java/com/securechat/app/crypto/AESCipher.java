package com.securechat.app.crypto;

import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM encryption and decryption for SecureChat messages.
 *
 * WHY AES-256-GCM:
 * - GCM (Galois/Counter Mode) provides both confidentiality AND integrity.
 * - The 128-bit authentication tag ensures ciphertext has not been tampered with.
 * - If even one bit of ciphertext is modified, decryption fails entirely (no garbage output).
 * - 256-bit key provides post-quantum resistance level security.
 *
 * CRITICAL RULES:
 * - NEVER reuse an IV with the same key. A new random IV is generated for every encryption call.
 * - NEVER use ECB or CBC mode for AES. Only GCM is acceptable.
 * - Always include Associated Authenticated Data (AAD) — sender + timestamp metadata.
 * - The auth tag is automatically appended to the ciphertext by Java's GCM implementation.
 */
public final class AESCipher {

    /**
     * Thread-safe SecureRandom instance for IV generation.
     * Uses the platform's strongest available RNG implementation.
     * NEVER use Math.random() or java.util.Random for crypto.
     */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private AESCipher() {
        // Prevent instantiation — all methods are static
    }

    /**
     * Generates a new random AES-256 key.
     *
     * @return 32 bytes of cryptographically secure random data
     */
    public static byte[] generateKey() {
        byte[] key = new byte[CryptoConstants.AES_KEY_SIZE_BYTES];
        SECURE_RANDOM.nextBytes(key);
        return key;
    }

    /**
     * Encrypts plaintext using AES-256-GCM with a fresh random IV.
     *
     * The output ciphertext includes the 16-byte GCM authentication tag appended
     * automatically by Java's Cipher implementation.
     *
     * @param plaintext The data to encrypt (message bytes)
     * @param key       The 256-bit (32-byte) AES key
     * @param aad       Associated Authenticated Data (e.g., senderId + timestamp).
     *                  AAD is authenticated but NOT encrypted — used to bind metadata.
     *                  May be null if no AAD is needed.
     * @return EncryptionResult containing the IV and ciphertext (with appended auth tag)
     * @throws SecurityException if encryption fails for any reason
     */
    public static EncryptionResult encrypt(byte[] plaintext, byte[] key, byte[] aad) {
        if (plaintext == null || plaintext.length == 0) {
            throw new IllegalArgumentException("Plaintext must not be null or empty");
        }
        if (key == null || key.length != CryptoConstants.AES_KEY_SIZE_BYTES) {
            throw new IllegalArgumentException("AES key must be exactly " +
                    CryptoConstants.AES_KEY_SIZE_BYTES + " bytes");
        }

        try {
            // Generate a fresh random IV for every encryption operation.
            // CRITICAL: Reusing an IV with the same key breaks GCM security entirely.
            byte[] iv = new byte[CryptoConstants.GCM_IV_SIZE_BYTES];
            SECURE_RANDOM.nextBytes(iv);

            SecretKeySpec keySpec = new SecretKeySpec(key, "AES");
            GCMParameterSpec paramSpec = new GCMParameterSpec(
                    CryptoConstants.GCM_TAG_LENGTH_BITS, iv);

            Cipher cipher = Cipher.getInstance(CryptoConstants.AES_ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, paramSpec);

            // Include metadata as AAD — this binds the ciphertext to the sender/timestamp.
            // Tampering with AAD will cause decryption to fail.
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }

            byte[] ciphertext = cipher.doFinal(plaintext);

            return new EncryptionResult(iv, ciphertext);

        } catch (Exception e) {
            throw new SecurityException("AES-256-GCM encryption failed: " + e.getMessage(), e);
        }
    }

    /**
     * Decrypts AES-256-GCM ciphertext and verifies the authentication tag.
     *
     * If the ciphertext or AAD has been tampered with, the GCM auth tag check fails
     * and a SecurityException is thrown — no garbage plaintext is returned.
     *
     * @param iv         The 12-byte Initialization Vector used during encryption
     * @param ciphertext The encrypted data with appended GCM auth tag
     * @param key        The 256-bit (32-byte) AES key
     * @param aad        The same Associated Authenticated Data used during encryption.
     *                   Must match exactly — any mismatch causes auth tag failure.
     * @return The decrypted plaintext bytes
     * @throws SecurityException if decryption or auth tag verification fails
     */
    public static byte[] decrypt(byte[] iv, byte[] ciphertext, byte[] key, byte[] aad) {
        if (iv == null || iv.length != CryptoConstants.GCM_IV_SIZE_BYTES) {
            throw new IllegalArgumentException("IV must be exactly " +
                    CryptoConstants.GCM_IV_SIZE_BYTES + " bytes");
        }
        if (ciphertext == null || ciphertext.length == 0) {
            throw new IllegalArgumentException("Ciphertext must not be null or empty");
        }
        if (key == null || key.length != CryptoConstants.AES_KEY_SIZE_BYTES) {
            throw new IllegalArgumentException("AES key must be exactly " +
                    CryptoConstants.AES_KEY_SIZE_BYTES + " bytes");
        }

        try {
            SecretKeySpec keySpec = new SecretKeySpec(key, "AES");
            GCMParameterSpec paramSpec = new GCMParameterSpec(
                    CryptoConstants.GCM_TAG_LENGTH_BITS, iv);

            Cipher cipher = Cipher.getInstance(CryptoConstants.AES_ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, keySpec, paramSpec);

            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }

            return cipher.doFinal(ciphertext);

        } catch (javax.crypto.AEADBadTagException e) {
            // This means the ciphertext was tampered with — the GCM auth tag doesn't match.
            throw new SecurityException(
                    "AES-GCM authentication failed — ciphertext has been tampered with", e);
        } catch (Exception e) {
            throw new SecurityException("AES-256-GCM decryption failed: " + e.getMessage(), e);
        }
    }

    /**
     * Securely wipes a key from memory by overwriting with zeros.
     * Call this after a key is no longer needed.
     *
     * @param key The key bytes to wipe
     */
    public static void wipeKey(byte[] key) {
        if (key != null) {
            Arrays.fill(key, (byte) 0);
        }
    }

    /**
     * Result container for AES-GCM encryption output.
     * Holds the IV and ciphertext (with appended auth tag) as separate fields.
     */
    public static final class EncryptionResult {
        private final byte[] iv;
        private final byte[] ciphertext;

        public EncryptionResult(byte[] iv, byte[] ciphertext) {
            this.iv = iv;
            this.ciphertext = ciphertext;
        }

        public byte[] getIv() { return iv; }
        public byte[] getCiphertext() { return ciphertext; }
    }
}
