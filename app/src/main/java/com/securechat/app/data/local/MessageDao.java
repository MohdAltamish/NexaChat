package com.securechat.app.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.securechat.app.data.model.Message;

import java.util.List;

/**
 * Data Access Object for messages.
 * All queries use Room's parameterized @Query annotations.
 * NEVER concatenate user input into SQL strings.
 */
@Dao
public interface MessageDao {

    /**
     * Returns all messages for a conversation, ordered by send time.
     * LiveData ensures the UI updates automatically when new messages arrive.
     */
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY sentAt ASC")
    LiveData<List<Message>> getMessagesForConversation(String conversationId);

    /**
     * Returns all messages for a conversation (non-LiveData, for background use).
     */
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY sentAt ASC")
    List<Message> getMessagesForConversationSync(String conversationId);

    /**
     * Inserts a new message, replacing on conflict (deduplication by primary key).
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertMessage(Message message);

    /**
     * Inserts multiple messages at once (for batch sync on reconnect).
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertMessages(List<Message> messages);

    /**
     * Updates a message's delivery status.
     */
    @Query("UPDATE messages SET status = :status WHERE id = :messageId")
    void updateStatus(String messageId, String status);

    /**
     * Updates delivered timestamp.
     */
    @Query("UPDATE messages SET status = 'delivered', deliveredAt = :deliveredAt WHERE id = :messageId")
    void markDelivered(String messageId, long deliveredAt);

    /**
     * Updates read timestamp.
     */
    @Query("UPDATE messages SET status = 'read', readAt = :readAt WHERE id = :messageId")
    void markRead(String messageId, long readAt);

    /**
     * Gets the most recent message in a conversation (for conversation list preview).
     */
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY sentAt DESC LIMIT 1")
    Message getLastMessage(String conversationId);

    /**
     * Gets count of unread messages in a conversation.
     */
    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :conversationId AND status != 'read' AND senderId != :currentUserId")
    int getUnreadCount(String conversationId, String currentUserId);

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId AND status != 'read' AND senderId != :currentUserId")
    List<Message> getUnreadMessagesSync(String conversationId, String currentUserId);

    @Query("UPDATE messages SET status = 'read', readAt = :readAt WHERE conversationId = :conversationId AND senderId != :currentUserId AND status != 'read'")
    void markConversationAsRead(String conversationId, String currentUserId, long readAt);

    /**
     * Deletes a specific message (soft delete — marks as deleted).
     */
    @Query("DELETE FROM messages WHERE id = :messageId")
    void deleteMessage(String messageId);

    /**
     * Checks if a message with this hash already exists (deduplication).
     */
    @Query("SELECT COUNT(*) FROM messages WHERE sha256Hash = :hash")
    int countByHash(String hash);

    /**
     * Gets all distinct conversation IDs (for building conversation list).
     */
    @Query("SELECT DISTINCT conversationId FROM messages ORDER BY sentAt DESC")
    List<String> getAllConversationIds();

    @Query("SELECT * FROM messages ORDER BY sentAt DESC")
    LiveData<List<Message>> getAllMessagesLive();
}
