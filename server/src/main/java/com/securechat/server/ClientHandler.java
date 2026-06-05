package com.securechat.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLSocket;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles a single client connection in its own thread.
 * Reads JSON messages from the socket, validates JWT tokens,
 * and routes to the appropriate handler.
 *
 * RULES:
 * - NEVER decrypt message content — only route ciphertext
 * - Validate all incoming JSON before processing
 * - Check required fields and types
 * - Log only connection events and error codes — NEVER log message content
 */
public class ClientHandler implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(ClientHandler.class);
    private static final ObjectMapper mapper = new ObjectMapper();

    private final SSLSocket socket;
    private final AuthService authService;
    private final MessageRouter messageRouter;
    private final DatabaseService databaseService;
    private final RateLimiter rateLimiter;
    private final ConcurrentHashMap<String, ClientHandler> onlineUsers;

    private BufferedReader reader;
    private BufferedWriter writer;
    private String userId;
    private String username;
    private boolean authenticated = false;

    public ClientHandler(SSLSocket socket, AuthService authService,
                          MessageRouter messageRouter, DatabaseService databaseService,
                          RateLimiter rateLimiter,
                          ConcurrentHashMap<String, ClientHandler> onlineUsers) {
        this.socket = socket;
        this.authService = authService;
        this.messageRouter = messageRouter;
        this.databaseService = databaseService;
        this.rateLimiter = rateLimiter;
        this.onlineUsers = onlineUsers;
    }

    @Override
    public void run() {
        try {
            reader = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new BufferedWriter(new OutputStreamWriter(
                    socket.getOutputStream(), StandardCharsets.UTF_8));

            String line;
            while ((line = reader.readLine()) != null) {
                try {
                    handleMessage(line);
                } catch (Exception e) {
                    log.error("Error processing message: {}", e.getMessage());
                    try {
                        sendError(500, "Internal server error", null);
                    } catch (Exception ex) {
                        log.error("Failed to send error response to client", ex);
                    }
                }
            }

        } catch (IOException e) {
            log.info("Client disconnected: {}", e.getMessage());
        } finally {
            cleanup();
        }
    }

    /**
     * Parses and routes an incoming JSON message.
     */
    private void handleMessage(String jsonLine) throws Exception {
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
    }

    private void handleLogin(JsonNode payload, String requestId) throws Exception {
        String user = payload.has("username") ? payload.get("username").asText() : null;
        String passwordHash = payload.has("passwordHash") ? payload.get("passwordHash").asText() : null;

        if (user == null || passwordHash == null) {
            sendError(400, "Missing username or passwordHash", requestId);
            return;
        }

        // Check rate limiting
        String clientIp = socket.getInetAddress().getHostAddress();
        if (!rateLimiter.allowLogin(user, clientIp)) {
            sendAuthFailure("Too many login attempts. Try again later.", 900);
            return;
        }

        AuthService.AuthResult result = authService.login(user, passwordHash, clientIp);

        if (result.isSuccess()) {
            this.userId = result.getUserId();
            this.username = user;
            this.authenticated = true;
            onlineUsers.put(userId, this);

            // Update online status
            databaseService.updateOnlineStatus(userId, true);

            sendAuthSuccess(result.getJwt(), result.getUserId());
            log.info("User authenticated successfully");
        } else {
            sendAuthFailure(result.getError(), 0);
        }
    }

    private void handleRegister(JsonNode payload, String requestId) throws Exception {
        String user = payload.has("username") ? payload.get("username").asText() : null;
        String email = payload.has("email") ? payload.get("email").asText() : null;
        String passwordHash = payload.has("passwordHash") ? payload.get("passwordHash").asText() : null;
        String rsaPublicKey = payload.has("rsaPublicKey") ? payload.get("rsaPublicKey").asText() : null;

        if (user == null || email == null || passwordHash == null) {
            sendError(400, "Missing required registration fields", requestId);
            return;
        }

        // Check rate limiting
        String clientIp = socket.getInetAddress().getHostAddress();
        if (!rateLimiter.allowRegistration(clientIp)) {
            sendAuthFailure("Too many registration attempts. Try again later.", 3600);
            return;
        }

        AuthService.AuthResult result = authService.register(
                user, email, passwordHash, rsaPublicKey, clientIp);

        if (result.isSuccess()) {
            this.userId = result.getUserId();
            this.username = user;
            this.authenticated = true;
            onlineUsers.put(userId, this);

            sendAuthSuccess(result.getJwt(), result.getUserId());
            log.info("New user registered successfully");
        } else {
            sendAuthFailure(result.getError(), 0);
        }
    }

    private void handleLogout() {
        authenticated = false;
        if (userId != null) {
            onlineUsers.remove(userId);
            databaseService.updateOnlineStatus(userId, false);
        }
        log.info("User logged out");
    }

    private void handleSendMessage(JsonNode payload, String requestId) throws Exception {
        // The server NEVER decrypts messages — it only routes encrypted payloads
        String toUserId = payload.has("to") ? payload.get("to").asText() : null;

        if (toUserId == null) {
            sendError(400, "Missing 'to' field in message", requestId);
            return;
        }

        // Check message rate limiting
        if (!rateLimiter.allowMessage(userId)) {
            sendError(429, "Message rate limit exceeded", requestId);
            return;
        }

        // Store encrypted message in database
        String messageId = databaseService.storeMessage(userId, toUserId, payload);

        // Send ACK to sender
        sendMessageAck(messageId, "sent");

        // Route to recipient if online
        messageRouter.routeMessage(userId, toUserId, messageId, payload);
    }

    private void handleMessageAck(JsonNode payload) throws Exception {
        String messageId = payload.has("messageId") ? payload.get("messageId").asText() : null;
        String status = payload.has("status") ? payload.get("status").asText() : null;

        if (messageId != null && status != null) {
            databaseService.updateMessageStatus(messageId, status);

            // Notify the sender about delivery status change
            messageRouter.routeAck(messageId, status);
        }
    }

    private void handleMessageRead(JsonNode payload) throws Exception {
        String messageId = payload.has("messageId") ? payload.get("messageId").asText() : null;

        if (messageId != null) {
            databaseService.updateMessageStatus(messageId, "read");
            messageRouter.routeAck(messageId, "read");
        }
    }

    private void handleKeyRequest(JsonNode payload, String requestId) throws Exception {
        String target = payload.has("targetUserId") ?
                payload.get("targetUserId").asText() : null;

        if (target == null) {
            sendError(400, "Missing targetUserId", requestId);
            return;
        }

        org.bson.Document user = databaseService.getUserByUsername(target);
        if (user == null) {
            user = databaseService.getUserById(target);
        }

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

    private void handleTypingIndicator(String type, JsonNode payload) throws Exception {
        String conversationId = payload.has("conversationId") ?
                payload.get("conversationId").asText() : null;

        if (conversationId != null) {
            messageRouter.routeTypingIndicator(userId, type, conversationId);
        }
    }

    // === Response helpers ===

    private boolean requireAuth(String requestId, JsonNode envelope) throws Exception {
        if (authenticated) {
            return true;
        }

        if (envelope.has("authorization")) {
            String jwt = envelope.get("authorization").asText();
            String validatedUserId = authService.validateToken(jwt);
            if (validatedUserId != null) {
                this.userId = validatedUserId;
                this.authenticated = true;
                onlineUsers.put(userId, this);
                databaseService.updateOnlineStatus(userId, true);
                return true;
            }
        }

        sendError(401, "Authentication required", requestId);
        return false;
    }

    private void sendAuthSuccess(String jwt, String userId) throws Exception {
        String response = String.format(
                "{\"type\":\"AUTH_SUCCESS\",\"payload\":{\"jwt\":\"%s\",\"userId\":\"%s\",\"expiresAt\":%d}}\n",
                jwt, userId, System.currentTimeMillis() + 3600000L);
        send(response);
    }

    private void sendAuthFailure(String error, int retryAfter) throws Exception {
        String response = String.format(
                "{\"type\":\"AUTH_FAILURE\",\"payload\":{\"error\":\"%s\",\"retryAfter\":%d}}\n",
                error, retryAfter);
        send(response);
    }

    private void sendMessageAck(String messageId, String status) throws Exception {
        String response = String.format(
                "{\"type\":\"MSG_ACK\",\"payload\":{\"messageId\":\"%s\",\"status\":\"%s\"}}\n",
                messageId, status);
        send(response);
    }

    private void sendError(int code, String message, String requestId) throws Exception {
        String response = String.format(
                "{\"type\":\"ERROR\",\"payload\":{\"code\":%d,\"message\":\"%s\",\"requestId\":\"%s\"}}\n",
                code, message, requestId != null ? requestId : "");
        send(response);
    }

    /**
     * Sends a JSON message to this client's socket.
     */
    public synchronized void send(String message) throws IOException {
        if (writer != null) {
            writer.write(message);
            writer.flush();
        }
    }

    private void cleanup() {
        if (userId != null) {
            onlineUsers.remove(userId);
            databaseService.updateOnlineStatus(userId, false);
            log.info("User disconnected, cleaned up");
        }

        try { if (reader != null) reader.close(); } catch (IOException ignored) {}
        try { if (writer != null) writer.close(); } catch (IOException ignored) {}
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
    }

    public String getUserId() { return userId; }
}
