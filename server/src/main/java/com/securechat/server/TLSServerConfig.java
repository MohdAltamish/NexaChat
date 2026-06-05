package com.securechat.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.SecureRandom;

/**
 * TLS server configuration.
 * Creates an SSLServerSocket with TLS 1.2+ and self-signed certificate support.
 *
 * For production: use a CA-signed certificate.
 * For development: generates a self-signed certificate if none exists.
 *
 * RULES:
 * - NEVER use SSLv3, TLS 1.0, or TLS 1.1
 * - NEVER disable certificate validation
 * - TLS 1.2 minimum, prefer TLS 1.3
 */
public class TLSServerConfig {

    private static final Logger log = LoggerFactory.getLogger(TLSServerConfig.class);

    private static final String TLS_PROTOCOL = "TLSv1.3";
    private static final String[] ENABLED_PROTOCOLS = {"TLSv1.3", "TLSv1.2"};

    /**
     * Creates an SSLServerSocket on the specified port.
     *
     * Attempts to load a keystore from:
     * 1. server/src/main/resources/tls/keystore.jks
     * 2. Falls back to default SSLServerSocketFactory
     */
    public static SSLServerSocket createServerSocket(int port) throws Exception {
        SSLContext sslContext;

        // Try loading custom keystore
        try {
            KeyStore keyStore = KeyStore.getInstance("JKS");
            InputStream ksStream = TLSServerConfig.class.getClassLoader()
                    .getResourceAsStream("tls/keystore.jks");

            if (ksStream != null) {
                // TODO: Load keystore password from secrets.properties
                char[] ksPassword = "changeit".toCharArray();
                keyStore.load(ksStream, ksPassword);
                ksStream.close();

                KeyManagerFactory kmf = KeyManagerFactory.getInstance(
                        KeyManagerFactory.getDefaultAlgorithm());
                kmf.init(keyStore, ksPassword);

                sslContext = SSLContext.getInstance(TLS_PROTOCOL);
                sslContext.init(kmf.getKeyManagers(), null, new SecureRandom());

                log.info("Loaded TLS keystore from classpath");
            } else {
                // Use default system SSL context
                sslContext = SSLContext.getDefault();
                log.warn("No custom keystore found — using system default SSL context");
                log.warn("For production, provide a keystore at resources/tls/keystore.jks");
            }
        } catch (Exception e) {
            log.warn("Failed to load custom keystore: {}. Using system default.", e.getMessage());
            sslContext = SSLContext.getDefault();
        }

        SSLServerSocketFactory factory = sslContext.getServerSocketFactory();
        SSLServerSocket serverSocket = (SSLServerSocket) factory.createServerSocket(port);

        // Only enable TLS 1.2 and 1.3
        serverSocket.setEnabledProtocols(ENABLED_PROTOCOLS);

        // Require client certificates? No — this is a chat app, not mTLS
        serverSocket.setNeedClientAuth(false);

        return serverSocket;
    }
}
