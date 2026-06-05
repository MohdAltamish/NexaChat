package com.securechat.app.crypto;

/**
 * Central constants for all cryptographic operations in SecureChat.
 *
 * WHY: Centralizing crypto constants prevents typos in algorithm strings,
 * ensures consistent key sizes across the app, and makes security audits easier.
 * Every crypto function in this package MUST reference these constants.
 *
 * NEVER change these values without a full security review.
 */
public final class CryptoConstants {

    private CryptoConstants() {
        // Prevent instantiation — this is a constants-only class
    }

    // ==================== AES-256-GCM ====================
    /** AES in GCM mode with no padding. NEVER use ECB or CBC mode. */
    public static final String AES_ALGORITHM = "AES/GCM/NoPadding";

    /** AES key size in bits. 256-bit provides 128-bit security level. */
    public static final int AES_KEY_SIZE_BITS = 256;

    /** AES key size in bytes. */
    public static final int AES_KEY_SIZE_BYTES = AES_KEY_SIZE_BITS / 8;

    /** GCM Initialization Vector (IV/nonce) size: 12 bytes (96 bits) per NIST recommendation.
     *  NEVER reuse an IV with the same key — this would compromise GCM's security entirely. */
    public static final int GCM_IV_SIZE_BYTES = 12;

    /** GCM authentication tag length in bits. 128 bits is the maximum and recommended value. */
    public static final int GCM_TAG_LENGTH_BITS = 128;

    // ==================== RSA ====================
    /** RSA with OAEP padding using SHA-256.
     *  NEVER use PKCS1v1.5 — it is vulnerable to Bleichenbacher's adaptive chosen-ciphertext attack. */
    public static final String RSA_ALGORITHM = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";

    /** RSA key generation algorithm name (for KeyPairGenerator). */
    public static final String RSA_KEY_ALGORITHM = "RSA";

    /** RSA key size in bits. 2048 is the minimum; prefer 4096 for new keys. */
    public static final int RSA_KEY_SIZE_BITS = 2048;

    // ==================== ANDROID KEYSTORE ====================
    /** Android Keystore provider name. */
    public static final String ANDROID_KEYSTORE = "AndroidKeyStore";

    /** Alias for the user's RSA keypair stored in Android Keystore.
     *  The private key NEVER leaves the Keystore — it is hardware-backed when available. */
    public static final String KEYSTORE_RSA_ALIAS = "SecureChat_RSA_Key";

    /** Alias for local AES encryption key (used for local data encryption). */
    public static final String KEYSTORE_AES_ALIAS = "SecureChat_Local_AES";

    // ==================== HASHING ====================
    /** SHA-256 algorithm name. NEVER use MD5 or SHA-1 for anything. */
    public static final String SHA_256 = "SHA-256";

    // ==================== ARGON2ID (Server-side) ====================
    /** Argon2id memory cost in KB. 64 MB makes GPU-based attacks infeasible. */
    public static final int ARGON2_MEMORY_KB = 65536;

    /** Argon2id iteration count. Higher = slower but more secure. */
    public static final int ARGON2_ITERATIONS = 3;

    /** Argon2id parallelism (number of threads used during hashing). */
    public static final int ARGON2_PARALLELISM = 2;

    /** Argon2id hash output length in bytes. 32 bytes = 256 bits. */
    public static final int ARGON2_HASH_LENGTH = 32;

    // ==================== JWT ====================
    /** JWT signing algorithm. HS256 = HMAC-SHA256. */
    public static final String JWT_ALGORITHM = "HS256";

    /** Access token expiry: 1 hour in milliseconds. */
    public static final long JWT_ACCESS_TOKEN_EXPIRY_MS = 60 * 60 * 1000L;

    /** Refresh token expiry: 30 days in milliseconds. */
    public static final long JWT_REFRESH_TOKEN_EXPIRY_MS = 30L * 24 * 60 * 60 * 1000L;

    // ==================== TLS ====================
    /** Minimum TLS version. NEVER allow SSLv3, TLS 1.0, or TLS 1.1. */
    public static final String TLS_VERSION_MIN = "TLSv1.2";

    /** Preferred TLS version. */
    public static final String TLS_VERSION_PREFERRED = "TLSv1.3";
}
