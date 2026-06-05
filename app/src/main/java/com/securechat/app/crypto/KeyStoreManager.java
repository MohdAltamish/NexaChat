package com.securechat.app.crypto;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKeys;

/**
 * Manages sensitive key-value storage using Android's EncryptedSharedPreferences.
 *
 * WHY ENCRYPTED SHARED PREFERENCES:
 * - Regular SharedPreferences stores data in plaintext XML on the filesystem.
 * - EncryptedSharedPreferences uses AES-256-SIV for keys and AES-256-GCM for values.
 * - The master key is stored in Android Keystore (hardware-backed when available).
 * - This is used for storing JWT tokens, session data, and user preferences.
 *
 * WHAT NOT TO STORE HERE:
 * - Private keys → use Android Keystore directly (RSAKeyManager)
 * - Messages → use Room database (also encrypted if needed)
 * - Passwords → NEVER stored anywhere, even encrypted
 */
public final class KeyStoreManager {

    private static final String PREFS_FILE_NAME = "securechat_encrypted_prefs";

    // Storage keys
    public static final String KEY_JWT_TOKEN = "jwt_token";
    public static final String KEY_REFRESH_TOKEN = "refresh_token";
    public static final String KEY_USER_ID = "user_id";
    public static final String KEY_USERNAME = "username";
    public static final String KEY_SESSION_ID = "session_id";

    private static SharedPreferences encryptedPrefs;

    private KeyStoreManager() {
        // Prevent instantiation
    }

    /**
     * Initializes the encrypted preferences store.
     * Must be called once from Application.onCreate() or before first use.
     *
     * @param context Application context
     * @throws SecurityException if initialization fails
     */
    public static synchronized void init(Context context) {
        if (encryptedPrefs != null) return;

        try {
            String masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC);

            encryptedPrefs = EncryptedSharedPreferences.create(
                    PREFS_FILE_NAME,
                    masterKeyAlias,
                    context.getApplicationContext(),
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );

        } catch (Exception e) {
            throw new SecurityException(
                    "Failed to initialize EncryptedSharedPreferences: " + e.getMessage(), e);
        }
    }

    /**
     * Stores a string value securely.
     *
     * @param key   The storage key
     * @param value The value to store (encrypted at rest)
     */
    public static void putString(String key, String value) {
        ensureInitialized();
        encryptedPrefs.edit().putString(key, value).apply();
    }

    /**
     * Retrieves a stored string value.
     *
     * @param key          The storage key
     * @param defaultValue The default value if key doesn't exist
     * @return The decrypted string value, or defaultValue
     */
    public static String getString(String key, String defaultValue) {
        ensureInitialized();
        return encryptedPrefs.getString(key, defaultValue);
    }

    /**
     * Stores a boolean value securely.
     */
    public static void putBoolean(String key, boolean value) {
        ensureInitialized();
        encryptedPrefs.edit().putBoolean(key, value).apply();
    }

    /**
     * Retrieves a stored boolean value.
     */
    public static boolean getBoolean(String key, boolean defaultValue) {
        ensureInitialized();
        return encryptedPrefs.getBoolean(key, defaultValue);
    }

    /**
     * Removes a specific key from storage.
     */
    public static void remove(String key) {
        ensureInitialized();
        encryptedPrefs.edit().remove(key).apply();
    }

    /**
     * Checks if a key exists in storage.
     */
    public static boolean contains(String key) {
        ensureInitialized();
        return encryptedPrefs.contains(key);
    }

    /**
     * Clears ALL stored data. Used on logout to wipe session data.
     */
    public static void clearAll() {
        ensureInitialized();
        encryptedPrefs.edit().clear().apply();
    }

    /**
     * Checks if a valid session token exists.
     *
     * @return true if a JWT token is stored
     */
    public static boolean hasValidSession() {
        return contains(KEY_JWT_TOKEN);
    }

    private static void ensureInitialized() {
        if (encryptedPrefs == null) {
            throw new IllegalStateException(
                    "KeyStoreManager not initialized. Call init(context) first.");
        }
    }
}
