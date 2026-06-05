package com.securechat.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SecureChat Server — Entry point.
 *
 * Runs a TLS server on port 8443 that accepts client connections.
 * Each client gets its own thread managed by an ExecutorService.
 *
 * Architecture:
 * - SSLServerSocket on port 8443 (TLS 1.2+)
 * - ExecutorService with bounded pool of 500 threads
 * - ConcurrentHashMap for online user registry
 * - NEVER stores or decrypts message content — only routes ciphertext
 *
 * Configuration loaded from secrets.properties:
 * - MONGODB_URI
 * - JWT_SECRET
 */
public class Server {

    private static final Logger log = LoggerFactory.getLogger(Server.class);

    private static final int DEFAULT_PORT = 8443;
    private static final int MAX_THREADS = 500;

    /** Registry of currently connected users: userId → ClientHandler */
    private static final ConcurrentHashMap<String, ClientHandler> onlineUsers =
            new ConcurrentHashMap<>();

    private static DatabaseService databaseService;
    private static AuthService authService;
    private static MessageRouter messageRouter;
    private static RateLimiter rateLimiter;

    public static void main(String[] args) {
        log.info("===========================================");
        log.info("  SecureChat Server v1.0.0 starting...");
        log.info("===========================================");

        try {
            // Load configuration
            Properties config = loadConfig();

            // Initialize services
            String mongoUri = config.getProperty("MONGODB_URI",
                    "mongodb://localhost:27017/securechat_db");
            String jwtSecret = config.getProperty("JWT_SECRET",
                    "CHANGE_THIS_TO_A_RANDOM_256_BIT_SECRET_KEY_IMMEDIATELY");

            databaseService = new DatabaseService(mongoUri);
            rateLimiter = new RateLimiter();
            authService = new AuthService(databaseService, jwtSecret, rateLimiter);
            messageRouter = new MessageRouter(onlineUsers, databaseService);

            // ── Start WebSocket server (port 8080) for browser clients ──
            int wsPort = Integer.parseInt(config.getProperty("WS_PORT", "8080"));
            NexaChatWebSocketServer wsServer = new NexaChatWebSocketServer(
                    wsPort, authService, messageRouter, databaseService, rateLimiter);
            wsServer.start();
            log.info("WebSocket server started on port {} (ws://localhost:{})", wsPort, wsPort);

            // ── Start TLS socket server (port 8443) for Android clients ──
            int port = Integer.parseInt(config.getProperty("PORT", String.valueOf(DEFAULT_PORT)));
            SSLServerSocket serverSocket = TLSServerConfig.createServerSocket(port);

            log.info("TLS server listening on port {} (TLS)", port);
            log.info("MongoDB connected: {}", mongoUri.replaceAll("://.*@", "://***@"));

            // Create bounded thread pool
            ExecutorService executor = Executors.newFixedThreadPool(MAX_THREADS);

            // Accept loop
            while (!serverSocket.isClosed()) {
                try {
                    SSLSocket clientSocket = (SSLSocket) serverSocket.accept();
                    log.info("New TLS connection from: {}", clientSocket.getInetAddress().getHostAddress());

                    ClientHandler handler = new ClientHandler(
                            clientSocket, authService, messageRouter, databaseService,
                            rateLimiter, onlineUsers);

                    executor.submit(handler);

                } catch (IOException e) {
                    log.error("Error accepting connection: {}", e.getMessage());
                }
            }

        } catch (Exception e) {
            log.error("Server startup failed: {}", e.getMessage(), e);
            System.exit(1);
        }
    }

    /**
     * Loads configuration from secrets.properties.
     * Falls back to environment variables, then defaults.
     */
    private static Properties loadConfig() {
        Properties props = new Properties();

        // Try loading from classpath
        try (InputStream is = Server.class.getClassLoader()
                .getResourceAsStream("secrets.properties")) {
            if (is != null) {
                props.load(is);
                log.info("Configuration loaded from secrets.properties");
            }
        } catch (IOException e) {
            log.warn("Could not load secrets.properties: {}", e.getMessage());
        }

        // Override with environment variables if present
        String envMongoUri = System.getenv("MONGODB_URI");
        if (envMongoUri != null) props.setProperty("MONGODB_URI", envMongoUri);

        String envJwtSecret = System.getenv("JWT_SECRET");
        if (envJwtSecret != null) props.setProperty("JWT_SECRET", envJwtSecret);

        String envPort = System.getenv("PORT");
        if (envPort != null) props.setProperty("PORT", envPort);

        return props;
    }

    public static ConcurrentHashMap<String, ClientHandler> getOnlineUsers() {
        return onlineUsers;
    }
}
