package com.securechat.app.network;

import com.securechat.app.crypto.CryptoConstants;

import java.security.MessageDigest;
import java.security.cert.X509Certificate;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * TLS configuration for SecureChat client connections.
 *
 * WHY THIS EXISTS:
 * - Enforces TLS 1.2+ (NEVER SSLv3, TLS 1.0, or TLS 1.1)
 * - Performs certificate pinning (SHA-256 fingerprint verification)
 * - Prevents MITM attacks even with valid CA-signed certificates
 *
 * RULES:
 * - NEVER set TrustAllCerts or a HostnameVerifier that returns true
 * - NEVER skip certificate validation
 * - Always verify the certificate fingerprint matches our pinned value
 */
public final class TLSConfig {

    // TODO: Replace with actual server certificate SHA-256 fingerprint
    // This is the SHA-256 hash of the server's certificate bytes (hex-encoded).
    // Generate with: openssl x509 -in server.crt -outform DER | sha256sum
    private static final String PINNED_CERT_FINGERPRINT =
            "7b076fd31a10de1958c5bda8c8458630d180d6f0f5d8bf2f5b52bfc94a0f1d36";

    private TLSConfig() {
        // Prevent instantiation
    }

    /**
     * Creates an SSLSocketFactory configured for TLS 1.2+ with system trust managers.
     *
     * @return configured SSLSocketFactory
     * @throws SecurityException if TLS configuration fails
     */
    public static SSLSocketFactory createSocketFactory() {
        try {
            SSLContext sslContext = SSLContext.getInstance(CryptoConstants.TLS_VERSION_PREFERRED);

            // Use the default system trust manager (respects network_security_config.xml)
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((java.security.KeyStore) null);

            sslContext.init(null, tmf.getTrustManagers(), new java.security.SecureRandom());

            return sslContext.getSocketFactory();

        } catch (Exception e) {
            throw new SecurityException("Failed to create TLS socket factory: " + e.getMessage(), e);
        }
    }

    /**
     * Configures an SSLSocket to only allow TLS 1.2 and TLS 1.3.
     * Disables all older, insecure TLS versions.
     *
     * @param socket The SSLSocket to configure
     */
    public static void configureSocket(SSLSocket socket) {
        // Only enable TLS 1.2 and 1.3 — never allow older versions
        socket.setEnabledProtocols(new String[]{
                CryptoConstants.TLS_VERSION_PREFERRED,
                CryptoConstants.TLS_VERSION_MIN
        });
    }

    /**
     * Verifies the server certificate's SHA-256 fingerprint against the pinned value.
     * This prevents MITM attacks even if the attacker has a valid CA-signed certificate.
     *
     * @param cert The server's X.509 certificate
     * @return true if the certificate fingerprint matches the pinned value
     * @throws SecurityException if fingerprint calculation fails
     */
    public static boolean verifyCertificatePin(X509Certificate cert) {
        if (cert == null) {
            return false;
        }

        try {
            MessageDigest md = MessageDigest.getInstance(CryptoConstants.SHA_256);
            byte[] certFingerprint = md.digest(cert.getEncoded());
            String fingerprintHex = bytesToHex(certFingerprint);
            return PINNED_CERT_FINGERPRINT.equalsIgnoreCase(fingerprintHex);

        } catch (Exception e) {
            throw new SecurityException(
                    "Certificate fingerprint verification failed: " + e.getMessage(), e);
        }
    }

    /**
     * Converts bytes to lowercase hex string.
     */
    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) sb.append('0');
            sb.append(hex);
        }
        return sb.toString();
    }
}
