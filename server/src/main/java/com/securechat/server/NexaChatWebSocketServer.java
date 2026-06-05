package com.securechat.server;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket server running on port 8080 for browser-based clients.
 *
 * Accepts WebSocket connections and delegates each one to a
 * {@link WebSocketClientHandler}, which uses the same JSON protocol
 * as the TLS socket server on port 8443.
 *
 * This enables full end-to-end testing of auth, messaging, and
 * MongoDB Atlas integration directly from the browser.
 */
public class NexaChatWebSocketServer extends WebSocketServer {

    private static final Logger log = LoggerFactory.getLogger(NexaChatWebSocketServer.class);

    private final AuthService authService;
    private final MessageRouter messageRouter;
    private final DatabaseService databaseService;
    private final RateLimiter rateLimiter;

    /** Registry of WebSocket-connected online users: userId → handler */
    private final ConcurrentHashMap<String, WebSocketClientHandler> onlineWsUsers =
            new ConcurrentHashMap<>();

    /** Maps each WebSocket connection to its handler */
    private final ConcurrentHashMap<WebSocket, WebSocketClientHandler> connectionMap =
            new ConcurrentHashMap<>();

    public NexaChatWebSocketServer(int port,
                                    AuthService authService,
                                    MessageRouter messageRouter,
                                    DatabaseService databaseService,
                                    RateLimiter rateLimiter) {
        super(new InetSocketAddress(port));
        this.authService = authService;
        this.messageRouter = messageRouter;
        this.databaseService = databaseService;
        this.rateLimiter = rateLimiter;
        setReuseAddr(true);
    }

    @Override
    public void onOpen(WebSocket conn, ClientHandshake handshake) {
        WebSocketClientHandler handler = new WebSocketClientHandler(
                conn, authService, messageRouter, databaseService, rateLimiter, onlineWsUsers);
        connectionMap.put(conn, handler);
        log.info("WebSocket client connected from: {}",
                conn.getRemoteSocketAddress() != null
                        ? conn.getRemoteSocketAddress().getAddress().getHostAddress()
                        : "unknown");
    }

    @Override
    public void onClose(WebSocket conn, int code, String reason, boolean remote) {
        WebSocketClientHandler handler = connectionMap.remove(conn);
        if (handler != null) {
            handler.cleanup();
        }
        log.info("WebSocket client disconnected (code={})", code);
    }

    @Override
    public void onMessage(WebSocket conn, String message) {
        WebSocketClientHandler handler = connectionMap.get(conn);
        if (handler != null) {
            handler.handleMessage(message);
        }
    }

    @Override
    public void onError(WebSocket conn, Exception ex) {
        log.error("WebSocket error: {}", ex.getMessage());
    }

    @Override
    public void onStart() {
        log.info("===========================================");
        log.info("  WebSocket server started on port {}  ", getPort());
        log.info("  Browser clients can connect via:      ");
        log.info("  ws://localhost:{}                     ", getPort());
        log.info("===========================================");
    }
}
