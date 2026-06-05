package com.securechat.app.data.repository;

import android.content.Context;

import androidx.lifecycle.LiveData;

import com.securechat.app.data.local.AppDatabase;
import com.securechat.app.data.local.MessageDao;
import com.securechat.app.data.model.Message;
import com.securechat.app.utils.Logger;

import java.util.List;

/**
 * Repository for message operations.
 * Coordinates between local Room cache and network layer.
 *
 * SECURITY:
 * - Messages are stored encrypted in Room (ciphertext only).
 * - Decryption happens in the ViewModel when preparing data for the UI.
 * - The repository NEVER handles plaintext message content.
 */
public class MessageRepository {

    private static final String TAG = "MessageRepository";

    private final MessageDao messageDao;

    public MessageRepository(Context context) {
        this.messageDao = AppDatabase.getInstance(context.getApplicationContext()).messageDao();
    }

    /**
     * Returns LiveData of messages for a conversation.
     * LiveData ensures automatic UI updates when messages change.
     */
    public LiveData<List<Message>> getMessages(String conversationId) {
        return messageDao.getMessagesForConversation(conversationId);
    }

    /**
     * Inserts a message into the local cache.
     * Must be called from a background thread.
     */
    public void insertMessage(Message message) {
        new Thread(() -> {
            try {
                // Deduplication check using SHA-256 hash
                if (message.getSha256Hash() != null) {
                    int existing = messageDao.countByHash(message.getSha256Hash());
                    if (existing > 0) {
                        Logger.d(TAG, "Duplicate message rejected: " + message.getId());
                        return;
                    }
                }
                messageDao.insertMessage(message);
            } catch (Exception e) {
                Logger.e(TAG, "Failed to insert message: " + e.getMessage());
            }
        }, "InsertMessageThread").start();
    }

    /**
     * Updates a message's delivery status.
     */
    public void updateMessageStatus(String messageId, String status) {
        new Thread(() -> {
            try {
                messageDao.updateStatus(messageId, status);
            } catch (Exception e) {
                Logger.e(TAG, "Failed to update message status: " + e.getMessage());
            }
        }, "UpdateStatusThread").start();
    }

    /**
     * Marks a message as delivered.
     */
    public void markDelivered(String messageId) {
        new Thread(() -> {
            try {
                messageDao.markDelivered(messageId, System.currentTimeMillis());
            } catch (Exception e) {
                Logger.e(TAG, "Failed to mark delivered: " + e.getMessage());
            }
        }, "MarkDeliveredThread").start();
    }

    /**
     * Marks a message as read.
     */
    public void markRead(String messageId) {
        new Thread(() -> {
            try {
                messageDao.markRead(messageId, System.currentTimeMillis());
            } catch (Exception e) {
                Logger.e(TAG, "Failed to mark read: " + e.getMessage());
            }
        }, "MarkReadThread").start();
    }

    /**
     * Gets unread count for a conversation.
     */
    public int getUnreadCount(String conversationId, String currentUserId) {
        return messageDao.getUnreadCount(conversationId, currentUserId);
    }

    /**
     * Gets all conversation IDs.
     */
    public List<String> getAllConversationIds() {
        return messageDao.getAllConversationIds();
    }

    public LiveData<List<Message>> getAllMessagesLive() {
        return messageDao.getAllMessagesLive();
    }

    public List<Message> getUnreadMessagesSync(String conversationId, String currentUserId) {
        return messageDao.getUnreadMessagesSync(conversationId, currentUserId);
    }

    public void markConversationAsRead(String conversationId, String currentUserId) {
        new Thread(() -> {
            try {
                messageDao.markConversationAsRead(conversationId, currentUserId, System.currentTimeMillis());
            } catch (Exception e) {
                Logger.e(TAG, "Failed to mark conversation as read: " + e.getMessage());
            }
        }, "MarkConversationAsReadThread").start();
    }
}
