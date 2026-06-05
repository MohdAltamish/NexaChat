package com.securechat.app.ui.home;

import android.content.Context;
import android.util.Base64;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.securechat.app.crypto.AESCipher;
import com.securechat.app.crypto.KeyStoreManager;
import com.securechat.app.crypto.RSAKeyManager;
import com.securechat.app.data.model.Conversation;
import com.securechat.app.data.model.Message;
import com.securechat.app.data.model.User;
import com.securechat.app.data.repository.MessageRepository;
import com.securechat.app.data.repository.UserRepository;
import com.securechat.app.utils.Logger;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ViewModel for the Home / Conversation List screen.
 * Dynamically constructs the conversation list from the local message database,
 * merges it with cached user data, and decrypts message previews in-memory.
 */
public class HomeViewModel extends ViewModel {

    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final MediatorLiveData<List<Conversation>> conversationsLiveData = new MediatorLiveData<>();
    private final MutableLiveData<Boolean> loadingLiveData = new MutableLiveData<>(false);
    private final String currentUserId;

    private List<Conversation> allConversations = new ArrayList<>();
    private String currentQuery = "";

    public HomeViewModel(Context context) {
        this.messageRepository = new MessageRepository(context);
        this.userRepository = new UserRepository(context);
        this.currentUserId = KeyStoreManager.getString(KeyStoreManager.KEY_USER_ID, "");

        // Set up MediatorLiveData to observe all messages in Room and rebuild conversation list automatically
        conversationsLiveData.addSource(messageRepository.getAllMessagesLive(), this::rebuildConversations);
    }

    /**
     * Rebuilds the conversation list from the raw messages cache.
     * Runs in a background thread and posts the result to the main thread.
     */
    private void rebuildConversations(List<Message> messages) {
        if (messages == null) {
            conversationsLiveData.postValue(new ArrayList<>());
            return;
        }

        loadingLiveData.postValue(true);
        new Thread(() -> {
            try {
                // Group messages by conversation ID
                Map<String, List<Message>> groupedMessages = new HashMap<>();
                for (Message msg : messages) {
                    String convId = msg.getConversationId();
                    if (convId == null) continue;
                    
                    if (!groupedMessages.containsKey(convId)) {
                        groupedMessages.put(convId, new ArrayList<>());
                    }
                    groupedMessages.get(convId).add(msg);
                }

                List<Conversation> list = new ArrayList<>();
                for (Map.Entry<String, List<Message>> entry : groupedMessages.entrySet()) {
                    String convId = entry.getKey();
                    List<Message> convMessages = entry.getValue();
                    if (convMessages.isEmpty()) continue;

                    // Message list is ordered by sentAt DESC, so first item is the most recent
                    Message lastMsg = convMessages.get(0);

                    // Identify participant ID
                    String participantId = lastMsg.getSenderId().equals(currentUserId)
                            ? lastMsg.getReceiverId() : lastMsg.getSenderId();

                    // Retrieve participant name/online status
                    User participant = userRepository.getUser(participantId);
                    String participantName = (participant != null && participant.getDisplayName() != null)
                            ? participant.getDisplayName() : participantId;
                    boolean online = participant != null && participant.isOnline();

                    // Count unread messages
                    int unread = 0;
                    for (Message msg : convMessages) {
                        if (!msg.getSenderId().equals(currentUserId) && !"read".equals(msg.getStatus())) {
                            unread++;
                        }
                    }

                    Conversation conv = new Conversation();
                    conv.setId(convId);
                    conv.setParticipantId(participantId);
                    conv.setParticipantName(participantName);
                    conv.setParticipantOnline(online);
                    conv.setLastMessageTime(lastMsg.getSentAt());
                    conv.setLastMessageSenderId(lastMsg.getSenderId());
                    conv.setUnreadCount(unread);

                    // Decrypt the last message preview in memory if possible
                    decryptMessagePreviewIfNeeded(lastMsg);
                    conv.setLastMessagePreview(lastMsg.getDecryptedText() != null
                            ? lastMsg.getDecryptedText() : "🔒 Encrypted message");

                    list.add(conv);
                }

                // Sort by last message time (most recent first)
                list.sort((c1, c2) -> Long.compare(c2.getLastMessageTime(), c1.getLastMessageTime()));

                allConversations = list;
                applyFilter();

            } catch (Exception e) {
                Logger.e("HomeViewModel", "Failed to rebuild conversations list: " + e.getMessage());
            } finally {
                loadingLiveData.postValue(false);
            }
        }, "RebuildConversationsThread").start();
    }

    /**
     * Decrypts the message preview in-memory without saving it back to SQLite in plaintext.
     */
    private void decryptMessagePreviewIfNeeded(Message message) {
        if (message.getDecryptedText() != null) return;
        if (message.getCiphertext() == null || message.getIv() == null || message.getEncryptedAESKey() == null) {
            return;
        }

        try {
            byte[] encryptedKeyBytes = Base64.decode(message.getEncryptedAESKey(), Base64.NO_WRAP);
            byte[] aesKeyBytes = RSAKeyManager.decryptWithPrivateKey(encryptedKeyBytes);
            byte[] ivBytes = Base64.decode(message.getIv(), Base64.NO_WRAP);
            byte[] ciphertextBytes = Base64.decode(message.getCiphertext(), Base64.NO_WRAP);
            
            byte[] decryptedBytes = AESCipher.decrypt(ivBytes, ciphertextBytes, aesKeyBytes, null);
            message.setDecryptedText(new String(decryptedBytes, StandardCharsets.UTF_8));
            
            AESCipher.wipeKey(aesKeyBytes);
        } catch (Exception e) {
            // Decryption failed (might be waiting for private key, or wrong key). Ignore for preview.
        }
    }

    /**
     * Applies the search query filter to the conversation list.
     */
    private void applyFilter() {
        if (currentQuery == null || currentQuery.trim().isEmpty()) {
            conversationsLiveData.postValue(allConversations);
            return;
        }

        String filterQuery = currentQuery.toLowerCase().trim();
        List<Conversation> filtered = new ArrayList<>();
        for (Conversation c : allConversations) {
            if (c.getParticipantName() != null && c.getParticipantName().toLowerCase().contains(filterQuery)) {
                filtered.add(c);
            }
        }
        conversationsLiveData.postValue(filtered);
    }

    /**
     * Filters conversations by search query.
     */
    public void searchConversations(String query) {
        this.currentQuery = query;
        applyFilter();
    }

    public LiveData<List<Conversation>> getConversationsLiveData() {
        return conversationsLiveData;
    }

    public LiveData<Boolean> getLoadingLiveData() {
        return loadingLiveData;
    }

    public LiveData<User> getUserByUsernameLive(String username) {
        return userRepository.getUserByUsernameLive(username);
    }
}
