package com.securechat.server;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Routes encrypted message payloads between clients.
 * NEVER decrypts message content — only reads routing metadata (to, from, messageId).
 *
 * If recipient is online → forward directly via their ClientHandler socket.
 * If recipient is offline → message stays in MongoDB for later delivery.
 */
public class MessageRouter {

    private static final Logger log = LoggerFactory.getLogger(MessageRouter.class);

    private final ConcurrentHashMap<String, ClientHandler> onlineUsers;
    private final DatabaseService databaseService;

    public MessageRouter(ConcurrentHashMap<String, ClientHandler> onlineUsers,
                          DatabaseService databaseService) {
        this.onlineUsers = onlineUsers;
        this.databaseService = databaseService;
    }

    /**
     * Routes an encrypted message to the recipient.
     * If the recipient is online, forwards immediately.
     * If offline, the message stays in MongoDB (stored by caller).
     */
    public void routeMessage(String senderId, String recipientId,
                              String messageId, JsonNode payload) {
        ClientHandler recipient = onlineUsers.get(recipientId);

        if (recipient != null) {
            try {
                String message = String.format(
                        "{\"type\":\"MSG_RECEIVED\",\"payload\":{\"messageId\":\"%s\",\"from\":\"%s\"," +
                                "\"iv\":\"%s\",\"ciphertext\":\"%s\",\"encryptedAESKey\":\"%s\"," +
                                "\"sentAt\":%d}}\n",
                        messageId,
                        senderId,
                        payload.has("iv") ? payload.get("iv").asText() : "",
                        payload.has("ciphertext") ? payload.get("ciphertext").asText() : "",
                        payload.has("encryptedAESKey") ? payload.get("encryptedAESKey").asText() : "",
                        System.currentTimeMillis());

                recipient.send(message);
                log.debug("Message routed to online user");

            } catch (IOException e) {
                log.error("Failed to route message to online user: {}", e.getMessage());
                // Message is already stored in DB, will be delivered on reconnect
            }
        } else {
            log.debug("Recipient offline, message stored for later delivery");
        }
    }

    /**
     * Routes a delivery acknowledgment to the message sender.
     */
    public void routeAck(String messageId, String status) {
        // Look up the sender from the message in DB
        String senderId = databaseService.getMessageSender(messageId);
        if (senderId == null) return;

        ClientHandler sender = onlineUsers.get(senderId);
        if (sender != null) {
            try {
                String ack = String.format(
                        "{\"type\":\"MSG_ACK\",\"payload\":{\"messageId\":\"%s\",\"status\":\"%s\"}}\n",
                        messageId, status);
                sender.send(ack);
            } catch (IOException e) {
                log.error("Failed to route ACK: {}", e.getMessage());
            }
        }
    }

    /**
     * Routes typing indicators to the other participant.
     */
    public void routeTypingIndicator(String senderId, String type, String conversationId) {
        // Find the other participant from the conversationId
        String[] parts = conversationId.split("_");
        if (parts.length != 2) return;

        String recipientId = parts[0].equals(senderId) ? parts[1] : parts[0];
        ClientHandler recipient = onlineUsers.get(recipientId);

        if (recipient != null) {
            try {
                String indicator = String.format(
                        "{\"type\":\"%s\",\"payload\":{\"conversationId\":\"%s\",\"userId\":\"%s\"}}\n",
                        type, conversationId, senderId);
                recipient.send(indicator);
            } catch (IOException e) {
                log.debug("Failed to route typing indicator: {}", e.getMessage());
            }
        }
    }
}
