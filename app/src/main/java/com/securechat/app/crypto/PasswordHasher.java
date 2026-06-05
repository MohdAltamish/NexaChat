package com.securechat.app.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/**
 * Password hashing utilities for SecureChat client.
 *
 * ARCHITECTURE DECISION:
 * - The server performs Argon2id hashing (the expensive, GPU-resistant hash).
 * - The client SHA-256 hashes the password before sending to the server.
 * - This means the plaintext password NEVER crosses the network.
 * - The server then applies Argon2id on top of the SHA-256 hash.
 * - Total chain: plaintext → SHA-256 (client) → Argon2id (server) → stored hash.
 *
 * WHY NOT Argon2 ON CLIENT:
 * - Argon2id requires native libraries that are complex to ship for all Android ABIs.
 * - SHA-256 pre-hashing provides defense-in-depth: even if TLS is somehow bypassed,
 *   the plaintext password is not exposed.
 * - The server still gets a unique-per-password input for Argon2id.
 *
 * RULES:
 * - NEVER store plaintext passwords anywhere.
 * - NEVER use char[] without wiping it after use.
 * - NEVER use MD5 or SHA-1 for any hashing.
 */
public final class PasswordHasher {

    private PasswordHasher() {
        // Prevent instantiation
    }

    /**
     * Hashes a password with SHA-256 for secure transmission to the server.
     * The char[] is wiped from memory immediately after hashing.
     *
     * @param password The user's plaintext password as a char array
     * @return Hex-encoded SHA-256 hash string
     * @throws SecurityException if hashing fails
     */
    public static String hashForTransmission(char[] password) {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("Password must not be null or empty");
        }

        try {
            // Convert char[] to bytes for hashing
            byte[] passwordBytes = new String(password).getBytes(StandardCharsets.UTF_8);

            MessageDigest digest = MessageDigest.getInstance(CryptoConstants.SHA_256);
            byte[] hash = digest.digest(passwordBytes);

            // Immediately wipe the password bytes from memory
            Arrays.fill(passwordBytes, (byte) 0);

            return bytesToHex(hash);

        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed to exist on all Java implementations
            throw new SecurityException("SHA-256 not available — this should never happen", e);
        } finally {
            // Wipe the original char array
            Arrays.fill(password, '\0');
        }
    }

    /**
     * Computes a SHA-256 hash of arbitrary data.
     * Used for message deduplication, key fingerprints, etc.
     *
     * @param data The data to hash
     * @return Hex-encoded SHA-256 hash string
     */
    public static String sha256Hex(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("Data must not be null");
        }

        try {
            MessageDigest digest = MessageDigest.getInstance(CryptoConstants.SHA_256);
            byte[] hash = digest.digest(data);
            return bytesToHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new SecurityException("SHA-256 not available", e);
        }
    }

    /**
     * Computes a SHA-256 hash of a string.
     *
     * @param input The string to hash
     * @return Hex-encoded SHA-256 hash string
     */
    public static String sha256Hex(String input) {
        if (input == null) {
            throw new IllegalArgumentException("Input must not be null");
        }
        return sha256Hex(input.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Converts a byte array to a lowercase hexadecimal string.
     *
     * @param bytes The byte array to convert
     * @return Lowercase hex string representation
     */
    private static String bytesToHex(byte[] bytes) {
        StringBuilder hexString = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }
}
