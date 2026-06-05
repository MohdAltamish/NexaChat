package com.securechat.app.data.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Message data model.
 * Maps to the 'messages' collection in MongoDB and local Room cache.
 * Per spec §4.3 — contains encrypted payload, delivery status, and metadata.
 *
 * SECURITY: This model stores ciphertext only. Plaintext is NEVER persisted.
 * Decryption happens in-memory when rendering in the UI.
 */
@Entity(tableName = "messages",
        indices = {
                @Index(value = {"conversationId", "sentAt"}),
                @Index(value = {"senderId", "sentAt"}),
                @Index(value = {"sha256Hash"}, unique = true)
        })
public class Message {

    @PrimaryKey
    @NonNull
    private String id;

    private String conversationId;
    private String senderId;
    private String receiverId;

    // Encrypted payload — NEVER store plaintext
    private String iv;              // Base64 encoded GCM IV
    private String ciphertext;      // Base64 encoded AES-256-GCM ciphertext
    private String encryptedAESKey; // Base64 encoded RSA-encrypted session key

    private String messageType;     // text, image, file, voice, system
    private String status;          // sending, sent, delivered, read, failed

    private long sentAt;
    private long deliveredAt;
    private long readAt;

    private boolean deletedForEveryone;
    private String replyToMessageId;
    private String sha256Hash;      // SHA-256 of iv+ciphertext for deduplication

    // Local-only field: decrypted text cached in memory (NOT persisted to Room)
    // This is set by the ChatViewModel after decryption
    private transient String decryptedText;

    public Message() {
        this.status = "sending";
        this.messageType = "text";
    }

    // Getters and setters
    @NonNull
    public String getId() { return id; }
    public void setId(@NonNull String id) { this.id = id; }

    public String getConversationId() { return conversationId; }
    public void setConversationId(String conversationId) { this.conversationId = conversationId; }

    public String getSenderId() { return senderId; }
    public void setSenderId(String senderId) { this.senderId = senderId; }

    public String getReceiverId() { return receiverId; }
    public void setReceiverId(String receiverId) { this.receiverId = receiverId; }

    public String getIv() { return iv; }
    public void setIv(String iv) { this.iv = iv; }

    public String getCiphertext() { return ciphertext; }
    public void setCiphertext(String ciphertext) { this.ciphertext = ciphertext; }

    public String getEncryptedAESKey() { return encryptedAESKey; }
    public void setEncryptedAESKey(String encryptedAESKey) { this.encryptedAESKey = encryptedAESKey; }

    public String getMessageType() { return messageType; }
    public void setMessageType(String messageType) { this.messageType = messageType; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public long getSentAt() { return sentAt; }
    public void setSentAt(long sentAt) { this.sentAt = sentAt; }

    public long getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(long deliveredAt) { this.deliveredAt = deliveredAt; }

    public long getReadAt() { return readAt; }
    public void setReadAt(long readAt) { this.readAt = readAt; }

    public boolean isDeletedForEveryone() { return deletedForEveryone; }
    public void setDeletedForEveryone(boolean deletedForEveryone) { this.deletedForEveryone = deletedForEveryone; }

    public String getReplyToMessageId() { return replyToMessageId; }
    public void setReplyToMessageId(String replyToMessageId) { this.replyToMessageId = replyToMessageId; }

    public String getSha256Hash() { return sha256Hash; }
    public void setSha256Hash(String sha256Hash) { this.sha256Hash = sha256Hash; }

    public String getDecryptedText() { return decryptedText; }
    public void setDecryptedText(String decryptedText) { this.decryptedText = decryptedText; }

    /**
     * Returns true if this message was sent by the given user.
     */
    public boolean isSentBy(String userId) {
        return senderId != null && senderId.equals(userId);
    }

    /**
     * Returns true if the message has been read.
     */
    public boolean isRead() {
        return "read".equals(status);
    }

    /**
     * Returns true if the message has been delivered.
     */
    public boolean isDelivered() {
        return "delivered".equals(status) || isRead();
    }
}
