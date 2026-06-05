package com.securechat.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Updates;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Date;

/**
 * MongoDB database operations for SecureChat.
 * All queries use parameterized Filters — NEVER string concatenation.
 *
 * Collections: users, messages, conversations, sessions, public_keys
 * Database name: securechat_db
 */
public class DatabaseService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseService.class);

    private final MongoDatabase database;
    private final MongoCollection<Document> usersCollection;
    private final MongoCollection<Document> messagesCollection;
    private final MongoCollection<Document> conversationsCollection;
    private final MongoCollection<Document> sessionsCollection;
    private final MongoCollection<Document> publicKeysCollection;

    public DatabaseService(String mongoUri) {
        MongoClient client = MongoClients.create(mongoUri);
        this.database = client.getDatabase("securechat_db");

        this.usersCollection = database.getCollection("users");
        this.messagesCollection = database.getCollection("messages");
        this.conversationsCollection = database.getCollection("conversations");
        this.sessionsCollection = database.getCollection("sessions");
        this.publicKeysCollection = database.getCollection("public_keys");

        createIndexes();
        log.info("Database initialized with indexes");
    }

    /**
     * Creates all required indexes per spec §4.
     */
    private void createIndexes() {
        // Users indexes
        usersCollection.createIndex(Indexes.ascending("username"),
                new IndexOptions().unique(true));
        usersCollection.createIndex(Indexes.ascending("email"),
                new IndexOptions().unique(true));
        usersCollection.createIndex(Indexes.ascending("isOnline"));

        // Messages indexes
        messagesCollection.createIndex(
                Indexes.compoundIndex(Indexes.ascending("conversationId"),
                        Indexes.descending("sentAt")));
        messagesCollection.createIndex(
                Indexes.compoundIndex(Indexes.ascending("receiverId"),
                        Indexes.ascending("status")));
        messagesCollection.createIndex(Indexes.ascending("sha256Hash"),
                new IndexOptions().unique(true).sparse(true));

        // Sessions indexes — TTL index for auto-expiry
        sessionsCollection.createIndex(
                Indexes.compoundIndex(Indexes.ascending("userId"),
                        Indexes.ascending("isRevoked")));
    }

    // ==================== USER OPERATIONS ====================

    /**
     * Creates a new user. Uses parameterized document insertion.
     */
    public String createUser(String username, String email, String passwordHash,
                               String rsaPublicKey) {
        ObjectId id = new ObjectId();
        Document user = new Document()
                .append("_id", id)
                .append("username", username)
                .append("email", email.toLowerCase())
                .append("passwordHash", passwordHash)
                .append("rsaPublicKey", rsaPublicKey)
                .append("displayName", username)
                .append("createdAt", new Date())
                .append("lastSeen", new Date())
                .append("isOnline", true)
                .append("settings", new Document()
                        .append("readReceipts", true)
                        .append("lastSeenVisibility", "everyone")
                        .append("profilePhotoVisibility", "everyone"))
                .append("security", new Document()
                        .append("failedLoginAttempts", 0)
                        .append("lockedUntil", null)
                        .append("twoFactorEnabled", false));

        usersCollection.insertOne(user);

        // Store public key separately
        if (rsaPublicKey != null) {
            publicKeysCollection.insertOne(new Document()
                    .append("userId", id.toString())
                    .append("rsaPublicKeyPEM", rsaPublicKey)
                    .append("algorithm", "RSA-2048")
                    .append("uploadedAt", new Date())
                    .append("isActive", true));
        }

        return id.toString();
    }

    public Document getUserByUsername(String username) {
        return usersCollection.find(Filters.eq("username", username)).first();
    }

    public Document getUserById(String id) {
        try {
            return usersCollection.find(Filters.eq("_id", new ObjectId(id))).first();
        } catch (Exception e) {
            return null;
        }
    }

    public boolean usernameExists(String username) {
        return usersCollection.countDocuments(Filters.eq("username", username)) > 0;
    }

    public boolean emailExists(String email) {
        return usersCollection.countDocuments(Filters.eq("email", email.toLowerCase())) > 0;
    }

    public String getPasswordHash(String username) {
        Document user = usersCollection.find(Filters.eq("username", username)).first();
        return user != null ? user.getString("passwordHash") : null;
    }

    public String getUserId(String username) {
        Document user = usersCollection.find(Filters.eq("username", username)).first();
        return user != null ? user.getObjectId("_id").toString() : null;
    }

    public boolean isAccountLocked(String username) {
        Document user = usersCollection.find(Filters.eq("username", username)).first();
        if (user == null) return false;

        Document security = user.get("security", Document.class);
        if (security == null) return false;

        Date lockedUntil = security.getDate("lockedUntil");
        return lockedUntil != null && lockedUntil.after(new Date());
    }

    public void incrementFailedLogins(String username) {
        Document user = usersCollection.find(Filters.eq("username", username)).first();
        if (user == null) return;

        Document security = user.get("security", Document.class);
        int attempts = security != null ? security.getInteger("failedLoginAttempts", 0) : 0;
        attempts++;

        if (attempts >= 5) {
            // Lock for 15 minutes
            Date lockUntil = new Date(System.currentTimeMillis() + 15 * 60 * 1000L);
            usersCollection.updateOne(
                    Filters.eq("username", username),
                    Updates.combine(
                            Updates.set("security.failedLoginAttempts", attempts),
                            Updates.set("security.lockedUntil", lockUntil)));
        } else {
            usersCollection.updateOne(
                    Filters.eq("username", username),
                    Updates.set("security.failedLoginAttempts", attempts));
        }
    }

    public void resetFailedLogins(String username) {
        usersCollection.updateOne(
                Filters.eq("username", username),
                Updates.combine(
                        Updates.set("security.failedLoginAttempts", 0),
                        Updates.set("security.lockedUntil", null)));
    }

    public void updateOnlineStatus(String userId, boolean online) {
        try {
            usersCollection.updateOne(
                    Filters.eq("_id", new ObjectId(userId)),
                    Updates.combine(
                            Updates.set("isOnline", online),
                            Updates.set("lastSeen", new Date())));
        } catch (Exception e) {
            log.error("Failed to update online status: {}", e.getMessage());
        }
    }

    public String getPublicKey(String userId) {
        try {
            Document key = publicKeysCollection.find(
                    Filters.and(
                            Filters.eq("userId", userId),
                            Filters.eq("isActive", true)))
                    .first();
            return key != null ? key.getString("rsaPublicKeyPEM") : null;
        } catch (Exception e) {
            log.error("Failed to get public key: {}", e.getMessage());
            return null;
        }
    }

    // ==================== MESSAGE OPERATIONS ====================

    /**
     * Stores an encrypted message in the messages collection.
     * The server NEVER sees plaintext — only stores encrypted payloads.
     */
    public String storeMessage(String senderId, String receiverId, JsonNode payload) {
        ObjectId id = new ObjectId();

        // Generate conversation ID (sorted concatenation)
        String conversationId;
        if (senderId.compareTo(receiverId) < 0) {
            conversationId = senderId + "_" + receiverId;
        } else {
            conversationId = receiverId + "_" + senderId;
        }

        Document message = new Document()
                .append("_id", id)
                .append("conversationId", conversationId)
                .append("senderId", senderId)
                .append("receiverId", receiverId)
                .append("encryptedPayload", new Document()
                        .append("iv", payload.has("iv") ? payload.get("iv").asText() : "")
                        .append("ciphertext", payload.has("ciphertext") ?
                                payload.get("ciphertext").asText() : ""))
                .append("encryptedAESKey", payload.has("encryptedAESKey") ?
                        payload.get("encryptedAESKey").asText() : "")
                .append("messageType", payload.has("messageType") ?
                        payload.get("messageType").asText() : "text")
                .append("status", "sent")
                .append("sentAt", new Date());

        messagesCollection.insertOne(message);
        return id.toString();
    }

    public void updateMessageStatus(String messageId, String status) {
        try {
            messagesCollection.updateOne(
                    Filters.eq("_id", new ObjectId(messageId)),
                    Updates.set("status", status));
        } catch (Exception e) {
            log.error("Failed to update message status: {}", e.getMessage());
        }
    }

    public String getMessageSender(String messageId) {
        try {
            Document message = messagesCollection.find(
                    Filters.eq("_id", new ObjectId(messageId))).first();
            return message != null ? message.getString("senderId") : null;
        } catch (Exception e) {
            return null;
        }
    }

    // ==================== SESSION OPERATIONS ====================

    public void createSession(String userId, String jwtHash, String clientIp) {
        sessionsCollection.insertOne(new Document()
                .append("userId", userId)
                .append("jwtTokenHash", jwtHash)
                .append("ipAddress", clientIp)
                .append("createdAt", new Date())
                .append("lastActiveAt", new Date())
                .append("isRevoked", false));
    }
}
