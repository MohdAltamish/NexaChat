package com.securechat.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.java_websocket.WebSocket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles a single WebSocket client connection.
 * Uses the exact same JSON protocol as {@link ClientHandler} (TLS socket version).
 *
 * Message types supported:
 *   AUTH_LOGIN, AUTH_REGISTER, AUTH_LOGOUT,
 *   MSG_SEND, MSG_ACK, MSG_READ,
 *   KEY_REQUEST, TYPING_START, TYPING_STOP
 */
public class WebSocketClientHandler {

    private static final Logger log = LoggerFactory.getLogger(WebSocketClientHandler.class);
    private static final ObjectMapper mapper = new ObjectMapper();

    private final WebSocket conn;
    private final AuthService authService;
    private final MessageRouter messageRouter;
    private final DatabaseService databaseService;
    private final RateLimiter rateLimiter;
    private final ConcurrentHashMap<String, WebSocketClientHandler> onlineWsUsers;

    private String userId;
    private String username;
    private boolean authenticated = false;

    public WebSocketClientHandler(WebSocket conn,
                                   AuthService authService,
                                   MessageRouter messageRouter,
                                   DatabaseService databaseService,
                                   RateLimiter rateLimiter,
                                   ConcurrentHashMap<String, WebSocketClientHandler> onlineWsUsers) {
        this.conn = conn;
        this.authService = authService;
        this.messageRouter = messageRouter;
        this.databaseService = databaseService;
        this.rateLimiter = rateLimiter;
        this.onlineWsUsers = onlineWsUsers;
    }

    /**
     * Called by NexaChatWebSocketServer when a message arrives on this connection.
     */
    public void handleMessage(String jsonLine) {
        try {
            JsonNode envelope = mapper.readTree(jsonLine);
            String type = envelope.has("type") ? envelope.get("type").asText() : null;
            String requestId = envelope.has("requestId") ? envelope.get("requestId").asText() : null;
            JsonNode payload = envelope.has("payload") ? envelope.get("payload") : null;

            if (type == null || payload == null) {
                sendError(400, "Missing required fields: type, payload", requestId);
                return;
            }

            switch (type) {
                case "AUTH_LOGIN":
                    handleLogin(payload, requestId);
                    break;
                case "AUTH_REGISTER":
                    handleRegister(payload, requestId);
                    break;
                case "AUTH_LOGOUT":
                    handleLogout();
                    break;
                case "MSG_SEND":
                    if (!requireAuth(requestId, envelope)) return;
                    handleSendMessage(payload, requestId);
                    break;
                case "MSG_ACK":
                    if (!requireAuth(requestId, envelope)) return;
                    handleMessageAck(payload);
                    break;
                case "MSG_READ":
                    if (!requireAuth(requestId, envelope)) return;
                    handleMessageRead(payload);
                    break;
                case "KEY_REQUEST":
                    if (!requireAuth(requestId, envelope)) return;
                    handleKeyRequest(payload, requestId);
                    break;
                case "TYPING_START":
                case "TYPING_STOP":
                    if (!requireAuth(requestId, envelope)) return;
                    handleTypingIndicator(type, payload);
                    break;
                default:
                    sendError(400, "Unknown message type: " + type, requestId);
            }
        } catch (Exception e) {
            log.error("Error processing WebSocket message: {}", e.getMessage());
            try { sendError(500, "Internal server error", null); } catch (Exception ignored) {}
        }
    }

    private void handleLogin(JsonNode payload, String requestId) {
        String user = payload.has("username") ? payload.get("username").asText() : null;
        String passwordHash = payload.has("passwordHash") ? payload.get("passwordHash").asText() : null;

        if (user == null || passwordHash == null) {
            sendError(400, "Missing username or passwordHash", requestId);
            return;
        }

        String clientIp = conn.getRemoteSocketAddress() != null
                ? conn.getRemoteSocketAddress().getAddress().getHostAddress() : "unknown";

        if (!rateLimiter.allowLogin(user, clientIp)) {
            sendAuthFailure("Too many login attempts. Try again later.", 900);
            return;
        }

        AuthService.AuthResult result = authService.login(user, passwordHash, clientIp);
        if (result.isSuccess()) {
            this.userId = result.getUserId();
            this.username = user;
            this.authenticated = true;
            onlineWsUsers.put(userId, this);
            databaseService.updateOnlineStatus(userId, true);
            sendAuthSuccess(result.getJwt(), result.getUserId());
            log.info("WebSocket user authenticated: {}", user);
        } else {
            sendAuthFailure(result.getError(), 0);
        }
    }

    private void handleRegister(JsonNode payload, String requestId) {
        String user = payload.has("username") ? payload.get("username").asText() : null;
        String email = payload.has("email") ? payload.get("email").asText() : null;
        String passwordHash = payload.has("passwordHash") ? payload.get("passwordHash").asText() : null;
        String rsaPublicKey = payload.has("rsaPublicKey") ? payload.get("rsaPublicKey").asText() : null;

        if (user == null || email == null || passwordHash == null) {
            sendError(400, "Missing required registration fields", requestId);
            return;
        }

        String clientIp = conn.getRemoteSocketAddress() != null
                ? conn.getRemoteSocketAddress().getAddress().getHostAddress() : "unknown";

        if (!rateLimiter.allowRegistration(clientIp)) {
            sendAuthFailure("Too many registration attempts. Try again later.", 3600);
            return;
        }

        AuthService.AuthResult result = authService.register(user, email, passwordHash, rsaPublicKey, clientIp);
        if (result.isSuccess()) {
            this.userId = result.getUserId();
            this.username = user;
            this.authenticated = true;
            onlineWsUsers.put(userId, this);
            sendAuthSuccess(result.getJwt(), result.getUserId());
            log.info("WebSocket user registered: {}", user);
        } else {
            sendAuthFailure(result.getError(), 0);
        }
    }

    private void handleLogout() {
        authenticated = false;
        if (userId != null) {
            onlineWsUsers.remove(userId);
            databaseService.updateOnlineStatus(userId, false);
        }
        log.info("WebSocket user logged out");
    }

    private void handleSendMessage(JsonNode payload, String requestId) {
        String toUserId = payload.has("to") ? payload.get("to").asText() : null;
        if (toUserId == null) {
            sendError(400, "Missing 'to' field in message", requestId);
            return;
        }
        if (!rateLimiter.allowMessage(userId)) {
            sendError(429, "Message rate limit exceeded", requestId);
            return;
        }
        String messageId = databaseService.storeMessage(userId, toUserId, payload);
        sendMessageAck(messageId, "sent");

        // Route to recipient if online on WebSocket
        WebSocketClientHandler recipient = onlineWsUsers.get(toUserId);
        if (recipient != null) {
            try {
                String msg = String.format(
                        "{\"type\":\"MSG_RECEIVED\",\"payload\":{\"messageId\":\"%s\",\"from\":\"%s\"," +
                        "\"iv\":\"%s\",\"ciphertext\":\"%s\",\"encryptedAESKey\":\"%s\",\"sentAt\":%d}}\n",
                        messageId, userId,
                        payload.has("iv") ? payload.get("iv").asText() : "",
                        payload.has("ciphertext") ? payload.get("ciphertext").asText() : "",
                        payload.has("encryptedAESKey") ? payload.get("encryptedAESKey").asText() : "",
                        System.currentTimeMillis());
                recipient.send(msg);
            } catch (Exception e) {
                log.error("Failed to route WS message: {}", e.getMessage());
            }
        }
    }

    private void handleMessageAck(JsonNode payload) {
        String messageId = payload.has("messageId") ? payload.get("messageId").asText() : null;
        String status = payload.has("status") ? payload.get("status").asText() : null;
        if (messageId != null && status != null) {
            databaseService.updateMessageStatus(messageId, status);
        }
    }

    private void handleMessageRead(JsonNode payload) {
        String messageId = payload.has("messageId") ? payload.get("messageId").asText() : null;
        if (messageId != null) {
            databaseService.updateMessageStatus(messageId, "read");
        }
    }

    private void handleKeyRequest(JsonNode payload, String requestId) {
        String target = payload.has("targetUserId") ? payload.get("targetUserId").asText() : null;
        if (target == null) {
            sendError(400, "Missing targetUserId", requestId);
            return;
        }
        org.bson.Document user = databaseService.getUserByUsername(target);
        if (user == null) user = databaseService.getUserById(target);

        if (user != null) {
            String resolvedUserId = user.getObjectId("_id").toString();
            String resolvedUsername = user.getString("username");
            String publicKeyPEM = databaseService.getPublicKey(resolvedUserId);
            if (publicKeyPEM != null) {
                String response = String.format(
                        "{\"type\":\"KEY_RESPONSE\",\"payload\":{\"userId\":\"%s\",\"username\":\"%s\",\"rsaPublicKeyPEM\":\"%s\"}}\n",
                        resolvedUserId, resolvedUsername, publicKeyPEM.replace("\n", "\\n"));
                send(response);
            } else {
                sendError(404, "Public key not found for user", requestId);
            }
        } else {
            sendError(404, "User not found", requestId);
        }
    }

    private void handleTypingIndicator(String type, JsonNode payload) {
        String conversationId = payload.has("conversationId") ? payload.get("conversationId").asText() : null;
        if (conversationId != null) {
            String[] parts = conversationId.split("_");
            if (parts.length == 2) {
                String recipientId = parts[0].equals(userId) ? parts[1] : parts[0];
                WebSocketClientHandler recipient = onlineWsUsers.get(recipientId);
                if (recipient != null) {
                    String indicator = String.format(
                            "{\"type\":\"%s\",\"payload\":{\"conversationId\":\"%s\",\"userId\":\"%s\"}}\n",
                            type, conversationId, userId);
                    try { recipient.send(indicator); } catch (Exception ignored) {}
                }
            }
        }
    }

    private boolean requireAuth(String requestId, JsonNode envelope) {
        if (authenticated) return true;
        if (envelope.has("authorization")) {
            String jwt = envelope.get("authorization").asText();
            String validatedUserId = authService.validateToken(jwt);
            if (validatedUserId != null) {
                this.userId = validatedUserId;
                this.authenticated = true;
                onlineWsUsers.put(userId, this);
                databaseService.updateOnlineStatus(userId, true);
                return true;
            }
        }
        sendError(401, "Authentication required", requestId);
        return false;
    }

    private void sendAuthSuccess(String jwt, String uid) {
        send(String.format(
                "{\"type\":\"AUTH_SUCCESS\",\"payload\":{\"jwt\":\"%s\",\"userId\":\"%s\",\"expiresAt\":%d}}\n",
                jwt, uid, System.currentTimeMillis() + 3600000L));
    }

    private void sendAuthFailure(String error, int retryAfter) {
        send(String.format(
                "{\"type\":\"AUTH_FAILURE\",\"payload\":{\"error\":\"%s\",\"retryAfter\":%d}}\n",
                error, retryAfter));
    }

    private void sendMessageAck(String messageId, String status) {
        send(String.format(
                "{\"type\":\"MSG_ACK\",\"payload\":{\"messageId\":\"%s\",\"status\":\"%s\"}}\n",
                messageId, status));
    }

    private void sendError(int code, String message, String requestId) {
        send(String.format(
                "{\"type\":\"ERROR\",\"payload\":{\"code\":%d,\"message\":\"%s\",\"requestId\":\"%s\"}}\n",
                code, message, requestId != null ? requestId : ""));
    }

    public synchronized void send(String message) {
        if (conn != null && conn.isOpen()) {
            conn.send(message.trim());
        }
    }

    public void cleanup() {
        if (userId != null) {
            onlineWsUsers.remove(userId);
            databaseService.updateOnlineStatus(userId, false);
        }
    }

    public String getUserId() { return userId; }
    public String getUsername() { return username; }
}
