package com.securechat.app.ui.chat;

import android.content.Context;
import android.util.Base64;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.securechat.app.crypto.AESCipher;
import com.securechat.app.crypto.CryptoConstants;
import com.securechat.app.crypto.KeyStoreManager;
import com.securechat.app.crypto.RSAKeyManager;
import com.securechat.app.data.model.Message;
import com.securechat.app.data.repository.MessageRepository;
import com.securechat.app.data.repository.UserRepository;
import com.securechat.app.network.MessageProtocol;
import com.securechat.app.service.ChatService;
import com.securechat.app.utils.Logger;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.List;

/**
 * ViewModel for the Chat / Message Thread screen.
 * Manages message list, E2E encryption/decryption, send operations, and typing indicators.
 */
public class ChatViewModel extends ViewModel {

    private static final String TAG = "ChatViewModel";

    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final MutableLiveData<Boolean> typingLiveData = new MutableLiveData<>(false);
    private String conversationId;
    private String currentUserId;

    public ChatViewModel(Context context) {
        this.messageRepository = new MessageRepository(context);
        this.userRepository = new UserRepository(context);
    }

    /**
     * Initializes the ViewModel with conversation context.
     */
    public void init(String conversationId, String currentUserId) {
        this.conversationId = conversationId;
        this.currentUserId = currentUserId;

        // Fetch recipient's public key if not already cached
        fetchRecipientPublicKeyIfNeeded();
    }

    /**
     * Returns LiveData of messages for the current conversation, mapped to decrypt them in memory.
     */
    public LiveData<List<Message>> getMessages() {
        if (conversationId == null) {
            return new MutableLiveData<>();
        }
        return androidx.lifecycle.Transformations.map(
                messageRepository.getMessages(conversationId),
                messages -> {
                    if (messages != null) {
                        for (Message message : messages) {
                            decryptMessageIfNeeded(message);
                        }
                    }
                    return messages;
                }
        );
    }

    /**
     * Decrypts a message's ciphertext in-memory using the private key in Android Keystore.
     */
    private void decryptMessageIfNeeded(Message message) {
        if (message.getDecryptedText() != null) return; // Already decrypted
        if (message.getCiphertext() == null || message.getIv() == null || message.getEncryptedAESKey() == null) {
            return;
        }

        try {
            // 1. Decrypt AES key using our RSA private key in Android Keystore
            byte[] encryptedKeyBytes = Base64.decode(message.getEncryptedAESKey(), Base64.NO_WRAP);
            byte[] aesKeyBytes = RSAKeyManager.decryptWithPrivateKey(encryptedKeyBytes);

            // 2. Decrypt ciphertext using decrypted AES key
            byte[] ivBytes = Base64.decode(message.getIv(), Base64.NO_WRAP);
            byte[] ciphertextBytes = Base64.decode(message.getCiphertext(), Base64.NO_WRAP);
            byte[] decryptedBytes = AESCipher.decrypt(ivBytes, ciphertextBytes, aesKeyBytes, null);

            String plaintext = new String(decryptedBytes, StandardCharsets.UTF_8);
            message.setDecryptedText(plaintext);

            // Wipe AES key bytes from memory
            AESCipher.wipeKey(aesKeyBytes);

        } catch (Exception e) {
            Logger.e(TAG, "Decryption failed for message: " + message.getId() + " - " + e.getMessage());
        }
    }

    /**
     * Sends an E2E encrypted text message.
     */
    public void sendMessage(String plaintext) {
        if (plaintext == null || plaintext.trim().isEmpty()) return;

        String recipientId = getRecipientId();
        if (recipientId == null) return;

        new Thread(() -> {
            try {
                // 1. Get recipient's public key from database
                String recipientPubKeyPEM = userRepository.getPublicKey(recipientId);
                if (recipientPubKeyPEM == null) {
                    Logger.w(TAG, "Recipient public key not found. Requesting from server.");
                    requestRecipientPublicKey(recipientId);
                    // Insert message locally as failed/pending or wait
                    return;
                }

                PublicKey recipientPubKey = getPublicKeyFromPEM(recipientPubKeyPEM);

                // 2. Generate a random AES-256 session key
                byte[] aesKey = AESCipher.generateKey();

                // 3. Encrypt the plaintext with AES-256-GCM
                byte[] plaintextBytes = plaintext.trim().getBytes(StandardCharsets.UTF_8);
                AESCipher.EncryptionResult encryptionResult = AESCipher.encrypt(plaintextBytes, aesKey, null);

                // 4. Encrypt the AES key for the recipient using B's public key
                byte[] encryptedKeyForReceiver = RSAKeyManager.encryptWithPublicKey(aesKey, recipientPubKey);
                String encryptedKeyForReceiverBase64 = Base64.encodeToString(encryptedKeyForReceiver, Base64.NO_WRAP);

                // 5. Encrypt the AES key for the sender (us) using our own public key (so we can decrypt it later in chat history)
                PublicKey ourPubKey = RSAKeyManager.getPublicKey();
                byte[] encryptedKeyForSender = RSAKeyManager.encryptWithPublicKey(aesKey, ourPubKey);
                String encryptedKeyForSenderBase64 = Base64.encodeToString(encryptedKeyForSender, Base64.NO_WRAP);

                String ivBase64 = Base64.encodeToString(encryptionResult.getIv(), Base64.NO_WRAP);
                String ciphertextBase64 = Base64.encodeToString(encryptionResult.getCiphertext(), Base64.NO_WRAP);

                // 6. Save encrypted message to local Room database (with our own encrypted AES key)
                Message localMessage = new Message();
                String msgId = java.util.UUID.randomUUID().toString();
                localMessage.setId(msgId);
                localMessage.setConversationId(conversationId);
                localMessage.setSenderId(currentUserId);
                localMessage.setReceiverId(recipientId);
                localMessage.setIv(ivBase64);
                localMessage.setCiphertext(ciphertextBase64);
                localMessage.setEncryptedAESKey(encryptedKeyForSenderBase64); // saved with our key
                localMessage.setMessageType("text");
                localMessage.setStatus("sending");
                localMessage.setSentAt(System.currentTimeMillis());
                localMessage.setDecryptedText(plaintext.trim()); // cached in memory for immediate display

                messageRepository.insertMessage(localMessage);

                // 7. Send the message encrypted for receiver to the server via ChatService
                String jwt = KeyStoreManager.getString(KeyStoreManager.KEY_JWT_TOKEN, null);
                if (jwt != null && ChatService.getInstance() != null) {
                    String msgJson = MessageProtocol.createSendMessage(
                            recipientId,
                            ivBase64,
                            ciphertextBase64,
                            encryptedKeyForReceiverBase64, // sent with receiver's key
                            "text",
                            null,
                            jwt
                    );
                    ChatService.getInstance().sendMessage(msgJson);
                } else {
                    Logger.e(TAG, "ChatService offline, message saved but not sent");
                    messageRepository.updateMessageStatus(msgId, "failed");
                }

                // Wipe AES key bytes from memory
                AESCipher.wipeKey(aesKey);

            } catch (Exception e) {
                Logger.e(TAG, "Failed to encrypt/send message: " + e.getMessage());
            }
        }, "SendMessageThread").start();
    }

    /**
     * Fetches recipient public key from server if not cached locally.
     */
    private void fetchRecipientPublicKeyIfNeeded() {
        String recipientId = getRecipientId();
        if (recipientId == null) return;

        new Thread(() -> {
            String pubKey = userRepository.getPublicKey(recipientId);
            if (pubKey == null) {
                requestRecipientPublicKey(recipientId);
            }
        }, "FetchPublicKeyThread").start();
    }

    private void requestRecipientPublicKey(String targetUserId) {
        String jwt = KeyStoreManager.getString(KeyStoreManager.KEY_JWT_TOKEN, null);
        if (jwt != null && ChatService.getInstance() != null) {
            String req = MessageProtocol.createKeyRequest(targetUserId, jwt);
            ChatService.getInstance().sendMessage(req);
        }
    }

    private String getRecipientId() {
        if (conversationId == null) return null;
        String[] parts = conversationId.split("_");
        if (parts.length != 2) return null;
        return parts[0].equals(currentUserId) ? parts[1] : parts[0];
    }

    private PublicKey getPublicKeyFromPEM(String pem) throws Exception {
        String cleanPem = pem.replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s+", "");
        byte[] keyBytes = Base64.decode(cleanPem, Base64.NO_WRAP);
        X509EncodedKeySpec spec = new X509EncodedKeySpec(keyBytes);
        KeyFactory kf = KeyFactory.getInstance(CryptoConstants.RSA_KEY_ALGORITHM);
        return kf.generatePublic(spec);
    }

    /**
     * Marks all messages in this conversation as read.
     */
    public void markConversationAsRead() {
        if (conversationId == null || currentUserId == null) return;
        new Thread(() -> {
            try {
                List<Message> unread = messageRepository.getUnreadMessagesSync(conversationId, currentUserId);
                if (unread != null && !unread.isEmpty()) {
                    String jwt = KeyStoreManager.getString(KeyStoreManager.KEY_JWT_TOKEN, null);
                    if (jwt != null && ChatService.getInstance() != null) {
                        for (Message msg : unread) {
                            String readMsg = MessageProtocol.createReadMessage(msg.getId(), jwt);
                            ChatService.getInstance().sendMessage(readMsg);
                        }
                    }
                }
                messageRepository.markConversationAsRead(conversationId, currentUserId);
            } catch (Exception e) {
                Logger.e(TAG, "Failed to mark conversation as read: " + e.getMessage());
            }
        }, "MarkConversationAsReadThread").start();
    }

    public LiveData<Boolean> getTypingLiveData() { return typingLiveData; }
    public String getCurrentUserId() { return currentUserId; }
}
