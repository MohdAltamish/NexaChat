package com.securechat.app.crypto;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.StringWriter;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.cert.Certificate;

import javax.crypto.Cipher;

/**
 * RSA-2048 key pair management using Android Keystore.
 *
 * WHY RSA-OAEP:
 * - RSA is used for asymmetric key exchange: encrypting AES session keys.
 * - OAEP with SHA-256 padding is the ONLY acceptable RSA padding mode.
 * - PKCS1v1.5 padding is NEVER used — it is vulnerable to Bleichenbacher's attack.
 *
 * KEY STORAGE:
 * - The private key is generated INSIDE Android Keystore and NEVER leaves it.
 * - Android Keystore uses hardware-backed storage (TEE/StrongBox) when available.
 * - The public key is exported in PEM format and uploaded to the server.
 * - Raw private key bytes are NEVER accessible — all operations use Keystore handles.
 */
public final class RSAKeyManager {

    private RSAKeyManager() {
        // Prevent instantiation — all methods are static
    }

    private static String getAlias() {
        String username = KeyStoreManager.getString(KeyStoreManager.KEY_USERNAME, null);
        if (username != null && !username.isEmpty()) {
            return CryptoConstants.KEYSTORE_RSA_ALIAS + "_" + username;
        }
        return CryptoConstants.KEYSTORE_RSA_ALIAS;
    }

    /**
     * Generates an RSA-2048 keypair directly in the Android Keystore.
     * The private key is hardware-backed and non-extractable.
     * Call this ONCE during user registration.
     *
     * @throws SecurityException if key generation fails
     */
    public static void generateKeyPairInKeystore() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_RSA,
                    CryptoConstants.ANDROID_KEYSTORE
            );

            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                    getAlias(),
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(CryptoConstants.RSA_KEY_SIZE_BITS)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    // Don't require user auth for key usage (can enable for biometric lock)
                    .setUserAuthenticationRequired(false)
                    .build();

            kpg.initialize(spec);
            kpg.generateKeyPair();

        } catch (Exception e) {
            throw new SecurityException("RSA keypair generation failed: " + e.getMessage(), e);
        }
    }

    /**
     * Checks whether an RSA keypair already exists in the Keystore.
     *
     * @return true if the keypair exists
     */
    public static boolean keyPairExists() {
        try {
            KeyStore ks = KeyStore.getInstance(CryptoConstants.ANDROID_KEYSTORE);
            ks.load(null);
            return ks.containsAlias(getAlias());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Retrieves the public key from the Keystore and exports it as a PEM string.
     * This PEM string is uploaded to the server during registration so other users
     * can encrypt AES session keys for us.
     *
     * @return PEM-encoded RSA public key string
     * @throws SecurityException if the key cannot be retrieved
     */
    public static String getPublicKeyPEM() {
        try {
            KeyStore ks = KeyStore.getInstance(CryptoConstants.ANDROID_KEYSTORE);
            ks.load(null);

            Certificate cert = ks.getCertificate(getAlias());
            if (cert == null) {
                throw new SecurityException("RSA certificate not found in Keystore");
            }

            PublicKey publicKey = cert.getPublicKey();
            String base64Key = Base64.encodeToString(publicKey.getEncoded(), Base64.NO_WRAP);

            return "-----BEGIN PUBLIC KEY-----\n" +
                     base64Key + "\n" +
                     "-----END PUBLIC KEY-----";

        } catch (SecurityException e) {
            throw e;
        } catch (Exception e) {
            throw new SecurityException("Failed to export public key: " + e.getMessage(), e);
        }
    }

    /**
     * Retrieves the raw PublicKey object from the Keystore.
     *
     * @return the PublicKey object
     * @throws SecurityException if the key cannot be retrieved
     */
    public static PublicKey getPublicKey() {
        try {
            KeyStore ks = KeyStore.getInstance(CryptoConstants.ANDROID_KEYSTORE);
            ks.load(null);

            Certificate cert = ks.getCertificate(getAlias());
            if (cert == null) {
                throw new SecurityException("RSA certificate not found in Keystore");
            }
            return cert.getPublicKey();

        } catch (SecurityException e) {
            throw e;
        } catch (Exception e) {
            throw new SecurityException("Failed to retrieve public key: " + e.getMessage(), e);
        }
    }

    /**
     * Encrypts data (typically an AES session key) with a recipient's RSA public key.
     * Uses OAEP padding with SHA-256 — NEVER PKCS1v1.5.
     *
     * @param data      The data to encrypt (max ~190 bytes for RSA-2048 with OAEP-SHA256)
     * @param publicKey The recipient's RSA public key
     * @return The encrypted data bytes
     * @throws SecurityException if encryption fails
     */
    public static byte[] encryptWithPublicKey(byte[] data, PublicKey publicKey) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("Data to encrypt must not be null or empty");
        }
        if (publicKey == null) {
            throw new IllegalArgumentException("Public key must not be null");
        }

        try {
            Cipher cipher = Cipher.getInstance(CryptoConstants.RSA_ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, publicKey);
            return cipher.doFinal(data);

        } catch (Exception e) {
            throw new SecurityException("RSA encryption failed: " + e.getMessage(), e);
        }
    }

    /**
     * Decrypts data using the private key stored in Android Keystore.
     * The private key NEVER leaves the Keystore — decryption happens inside the TEE/StrongBox.
     *
     * @param encryptedData The RSA-encrypted data
     * @return The decrypted plaintext bytes (typically an AES session key)
     * @throws SecurityException if decryption fails
     */
    public static byte[] decryptWithPrivateKey(byte[] encryptedData) {
        if (encryptedData == null || encryptedData.length == 0) {
            throw new IllegalArgumentException("Encrypted data must not be null or empty");
        }

        try {
            KeyStore ks = KeyStore.getInstance(CryptoConstants.ANDROID_KEYSTORE);
            ks.load(null);

            PrivateKey privateKey = (PrivateKey) ks.getKey(
                    getAlias(), null);
            if (privateKey == null) {
                throw new SecurityException("RSA private key not found in Keystore");
            }

            Cipher cipher = Cipher.getInstance(CryptoConstants.RSA_ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, privateKey);
            return cipher.doFinal(encryptedData);

        } catch (SecurityException e) {
            throw e;
        } catch (Exception e) {
            throw new SecurityException("RSA decryption failed: " + e.getMessage(), e);
        }
    }
}
