package com.securechat.app.data.model;

/**
 * Conversation data model.
 * Maps to the 'conversations' collection in MongoDB.
 * Per spec §4.4 — the conversation ID is a sorted concatenation of two user IDs.
 *
 * SECURITY: The lastMessage preview is ALWAYS '🔒 Encrypted message' — never plaintext.
 */
public class Conversation {

    private String id; // conversationId = sorted userA_userB
    private String participantId; // The other user's ID
    private String participantName;
    private String participantAvatar;
    private boolean participantOnline;

    private String lastMessagePreview; // Always encrypted placeholder
    private long lastMessageTime;
    private String lastMessageSenderId;

    private int unreadCount;
    private boolean isPinned;
    private boolean isMuted;

    public Conversation() {
        this.lastMessagePreview = "🔒 Encrypted message";
        this.unreadCount = 0;
        this.isPinned = false;
        this.isMuted = false;
    }

    /**
     * Generates a conversation ID from two user IDs.
     * The IDs are sorted alphabetically to ensure consistency.
     */
    public static String generateId(String userId1, String userId2) {
        if (userId1.compareTo(userId2) < 0) {
            return userId1 + "_" + userId2;
        } else {
            return userId2 + "_" + userId1;
        }
    }

    // Getters and setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getParticipantId() { return participantId; }
    public void setParticipantId(String participantId) { this.participantId = participantId; }

    public String getParticipantName() { return participantName; }
    public void setParticipantName(String participantName) { this.participantName = participantName; }

    public String getParticipantAvatar() { return participantAvatar; }
    public void setParticipantAvatar(String participantAvatar) { this.participantAvatar = participantAvatar; }

    public boolean isParticipantOnline() { return participantOnline; }
    public void setParticipantOnline(boolean participantOnline) { this.participantOnline = participantOnline; }

    public String getLastMessagePreview() { return lastMessagePreview; }
    public void setLastMessagePreview(String lastMessagePreview) { this.lastMessagePreview = lastMessagePreview; }

    public long getLastMessageTime() { return lastMessageTime; }
    public void setLastMessageTime(long lastMessageTime) { this.lastMessageTime = lastMessageTime; }

    public String getLastMessageSenderId() { return lastMessageSenderId; }
    public void setLastMessageSenderId(String lastMessageSenderId) { this.lastMessageSenderId = lastMessageSenderId; }

    public int getUnreadCount() { return unreadCount; }
    public void setUnreadCount(int unreadCount) { this.unreadCount = unreadCount; }

    public boolean isPinned() { return isPinned; }
    public void setPinned(boolean pinned) { isPinned = pinned; }

    public boolean isMuted() { return isMuted; }
    public void setMuted(boolean muted) { isMuted = muted; }
}
