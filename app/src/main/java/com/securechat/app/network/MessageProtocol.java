package com.securechat.app.network;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.UUID;

/**
 * Wire protocol for SecureChat messages.
 * All messages are JSON objects followed by newline (\n) as delimiter.
 * Each message has: type, requestId, timestamp, payload.
 *
 * The server only reads type, requestId, senderId, and receiverId in cleartext.
 * The actual message content (payload.ciphertext) is always encrypted.
 */
public final class MessageProtocol {

    private static final Gson GSON = new Gson();

    // Message types — per spec §6.2
    public static final String AUTH_LOGIN = "AUTH_LOGIN";
    public static final String AUTH_REGISTER = "AUTH_REGISTER";
    public static final String AUTH_LOGOUT = "AUTH_LOGOUT";
    public static final String AUTH_SUCCESS = "AUTH_SUCCESS";
    public static final String AUTH_FAILURE = "AUTH_FAILURE";

    public static final String KEY_REQUEST = "KEY_REQUEST";
    public static final String KEY_RESPONSE = "KEY_RESPONSE";

    public static final String MSG_SEND = "MSG_SEND";
    public static final String MSG_RECEIVED = "MSG_RECEIVED";
    public static final String MSG_ACK = "MSG_ACK";
    public static final String MSG_READ = "MSG_READ";
    public static final String MSG_DELETE = "MSG_DELETE";

    public static final String PRESENCE_ONLINE = "PRESENCE_ONLINE";
    public static final String PRESENCE_OFFLINE = "PRESENCE_OFFLINE";
    public static final String TYPING_START = "TYPING_START";
    public static final String TYPING_STOP = "TYPING_STOP";

    public static final String ERROR = "ERROR";

    private MessageProtocol() {
        // Prevent instantiation
    }

    /**
     * Creates a message envelope with type, request ID, timestamp, and payload.
     *
     * @param type    The message type (e.g., AUTH_LOGIN, MSG_SEND)
     * @param payload The JSON payload object
     * @return JSON string ready for wire transmission (with newline delimiter)
     */
    public static String createMessage(String type, JsonObject payload) {
        JsonObject envelope = new JsonObject();
        envelope.addProperty("type", type);
        envelope.addProperty("requestId", UUID.randomUUID().toString());
        envelope.addProperty("timestamp", System.currentTimeMillis());
        envelope.add("payload", payload);
        return GSON.toJson(envelope) + "\n";
    }

    /**
     * Creates a message envelope with JWT auth token attached.
     *
     * @param type    The message type
     * @param payload The JSON payload object
     * @param jwt     The JWT authorization token
     * @return JSON string ready for wire transmission
     */
    public static String createAuthenticatedMessage(String type, JsonObject payload, String jwt) {
        JsonObject envelope = new JsonObject();
        envelope.addProperty("type", type);
        envelope.addProperty("requestId", UUID.randomUUID().toString());
        envelope.addProperty("timestamp", System.currentTimeMillis());
        envelope.addProperty("authorization", jwt);
        envelope.add("payload", payload);
        return GSON.toJson(envelope) + "\n";
    }

    /**
     * Creates an AUTH_LOGIN message.
     */
    public static String createLoginMessage(String username, String passwordHash) {
        JsonObject payload = new JsonObject();
        payload.addProperty("username", username);
        payload.addProperty("passwordHash", passwordHash);
        return createMessage(AUTH_LOGIN, payload);
    }

    /**
     * Creates an AUTH_REGISTER message.
     */
    public static String createRegisterMessage(String username, String email,
                                                String passwordHash, String rsaPublicKeyPEM) {
        JsonObject payload = new JsonObject();
        payload.addProperty("username", username);
        payload.addProperty("email", email);
        payload.addProperty("passwordHash", passwordHash);
        payload.addProperty("rsaPublicKey", rsaPublicKeyPEM);
        return createMessage(AUTH_REGISTER, payload);
    }

    /**
     * Creates a MSG_SEND message with encrypted payload.
     */
    public static String createSendMessage(String toUserId, String iv, String ciphertext,
                                            String encryptedAESKey, String messageType,
                                            String replyToId, String jwt) {
        JsonObject payload = new JsonObject();
        payload.addProperty("to", toUserId);
        payload.addProperty("iv", iv);
        payload.addProperty("ciphertext", ciphertext);
        payload.addProperty("encryptedAESKey", encryptedAESKey);
        payload.addProperty("messageType", messageType);
        if (replyToId != null) {
            payload.addProperty("replyTo", replyToId);
        }
        return createAuthenticatedMessage(MSG_SEND, payload, jwt);
    }

    /**
     * Creates a KEY_REQUEST message to fetch a user's public key.
     */
    public static String createKeyRequest(String targetUserId, String jwt) {
        JsonObject payload = new JsonObject();
        payload.addProperty("targetUserId", targetUserId);
        return createAuthenticatedMessage(KEY_REQUEST, payload, jwt);
    }

    /**
     * Creates a TYPING_START message.
     */
    public static String createTypingStart(String conversationId, String jwt) {
        JsonObject payload = new JsonObject();
        payload.addProperty("conversationId", conversationId);
        return createAuthenticatedMessage(TYPING_START, payload, jwt);
    }

    /**
     * Creates a TYPING_STOP message.
     */
    public static String createTypingStop(String conversationId, String jwt) {
        JsonObject payload = new JsonObject();
        payload.addProperty("conversationId", conversationId);
        return createAuthenticatedMessage(TYPING_STOP, payload, jwt);
    }

    /**
     * Creates a MSG_ACK (delivery acknowledgment) message.
     */
    public static String createAckMessage(String messageId, String status, String jwt) {
        JsonObject payload = new JsonObject();
        payload.addProperty("messageId", messageId);
        payload.addProperty("status", status);
        return createAuthenticatedMessage(MSG_ACK, payload, jwt);
    }

    /**
     * Creates a MSG_READ message.
     */
    public static String createReadMessage(String messageId, String jwt) {
        JsonObject payload = new JsonObject();
        payload.addProperty("messageId", messageId);
        payload.addProperty("readAt", System.currentTimeMillis());
        return createAuthenticatedMessage(MSG_READ, payload, jwt);
    }

    /**
     * Parses a JSON line received from the server into a JsonObject.
     *
     * @param jsonLine The raw JSON string (without trailing newline)
     * @return Parsed JsonObject
     * @throws com.google.gson.JsonSyntaxException if the JSON is malformed
     */
    public static JsonObject parseMessage(String jsonLine) {
        if (jsonLine == null || jsonLine.trim().isEmpty()) {
            throw new IllegalArgumentException("Cannot parse null or empty message");
        }
        return JsonParser.parseString(jsonLine.trim()).getAsJsonObject();
    }

    /**
     * Extracts the message type from a parsed envelope.
     */
    public static String getType(JsonObject envelope) {
        return envelope.has("type") ? envelope.get("type").getAsString() : null;
    }

    /**
     * Extracts the payload from a parsed envelope.
     */
    public static JsonObject getPayload(JsonObject envelope) {
        return envelope.has("payload") ? envelope.getAsJsonObject("payload") : null;
    }

    /**
     * Extracts the request ID from a parsed envelope.
     */
    public static String getRequestId(JsonObject envelope) {
        return envelope.has("requestId") ? envelope.get("requestId").getAsString() : null;
    }
}
