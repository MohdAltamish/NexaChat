package com.securechat.app.service;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.securechat.app.R;
import com.securechat.app.SecureChatApplication;
import com.securechat.app.crypto.KeyStoreManager;
import com.securechat.app.data.model.Message;
import com.securechat.app.data.model.User;
import com.securechat.app.data.repository.MessageRepository;
import com.securechat.app.data.repository.UserRepository;
import com.securechat.app.network.MessageProtocol;
import com.securechat.app.network.NetworkThread;
import com.securechat.app.network.SocketClient;
import com.securechat.app.utils.Constants;
import com.securechat.app.utils.Logger;

import com.google.gson.JsonObject;

/**
 * Foreground service maintaining the persistent socket connection to the server.
 * Runs as a foreground service to keep the connection alive even when the app is backgrounded.
 *
 * Handles:
 * - Maintaining the TLS socket connection
 * - Receiving incoming messages
 * - Sending message acknowledgments
 * - Reconnecting on disconnect
 */
public class ChatService extends Service implements NetworkThread.MessageListener {

    private static final String TAG = "ChatService";
    private static final int NOTIFICATION_ID = 1;

    private static volatile ChatService instance;

    private NetworkThread networkThread;
    private SocketClient socketClient;
    private UserRepository userRepository;
    private MessageRepository messageRepository;

    public static ChatService getInstance() {
        return instance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        userRepository = new UserRepository(this);
        messageRepository = new MessageRepository(this);
        Logger.i(TAG, "ChatService created");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Start as foreground service
        Notification notification = new NotificationCompat.Builder(this, SecureChatApplication.CHANNEL_SERVICE)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.notification_service_text))
                .setSmallIcon(R.drawable.ic_lock)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .build();

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        // Start network connection
        connectToServer();

        return START_STICKY;
    }

    private synchronized void connectToServer() {
        if (networkThread != null && networkThread.isRunning()) {
            Logger.d(TAG, "Already connected, skipping");
            return;
        }

        socketClient = new SocketClient(
                Constants.getServerHost(this),
                Constants.getServerPort(this));

        networkThread = new NetworkThread(socketClient);
        networkThread.setListener(this);

        String jwt = KeyStoreManager.getString(KeyStoreManager.KEY_JWT_TOKEN, null);
        if (jwt != null) {
            networkThread.setJwtToken(jwt);
        }

        networkThread.start();
    }

    public void sendMessage(String messageJson) {
        if (networkThread != null && networkThread.isRunning()) {
            networkThread.sendMessage(messageJson);
        } else {
            Logger.w(TAG, "Network thread not running, message queued locally only");
        }
    }

    @Override
    public void onMessageReceived(JsonObject envelope) {
        String type = MessageProtocol.getType(envelope);
        JsonObject payload = MessageProtocol.getPayload(envelope);
        if (type == null || payload == null) return;

        Logger.d(TAG, "Message received from server: " + type);

        switch (type) {
            case MessageProtocol.MSG_RECEIVED:
                handleMsgReceived(payload);
                break;
            case MessageProtocol.MSG_ACK:
                handleMsgAck(payload);
                break;
            case MessageProtocol.KEY_RESPONSE:
                handleKeyResponse(payload);
                break;
            case MessageProtocol.PRESENCE_ONLINE:
                handlePresence(payload, true);
                break;
            case MessageProtocol.PRESENCE_OFFLINE:
                handlePresence(payload, false);
                break;
        }
    }

    private void handleMsgReceived(JsonObject payload) {
        try {
            String messageId = payload.get("messageId").getAsString();
            String fromUserId = payload.get("from").getAsString();
            String iv = payload.get("iv").getAsString();
            String ciphertext = payload.get("ciphertext").getAsString();
            String encryptedAESKey = payload.get("encryptedAESKey").getAsString();
            long sentAt = payload.get("sentAt").getAsLong();

            String currentUserId = KeyStoreManager.getString(KeyStoreManager.KEY_USER_ID, "");
            String conversationId = com.securechat.app.data.model.Conversation.generateId(currentUserId, fromUserId);

            Message message = new Message();
            message.setId(messageId);
            message.setConversationId(conversationId);
            message.setSenderId(fromUserId);
            message.setReceiverId(currentUserId);
            message.setIv(iv);
            message.setCiphertext(ciphertext);
            message.setEncryptedAESKey(encryptedAESKey);
            message.setMessageType("text");
            message.setStatus("delivered");
            message.setSentAt(sentAt);
            message.setDeliveredAt(System.currentTimeMillis());

            // Insert into local cache
            messageRepository.insertMessage(message);

            // Send MSG_ACK back to server (status = delivered)
            String jwt = KeyStoreManager.getString(KeyStoreManager.KEY_JWT_TOKEN, null);
            if (jwt != null) {
                String ack = MessageProtocol.createAckMessage(messageId, "delivered", jwt);
                sendMessage(ack);
            }

            // Show secure notification
            NotificationHelper.showMessageNotification(this, fromUserId, conversationId);

        } catch (Exception e) {
            Logger.e(TAG, "Error handling received message: " + e.getMessage());
        }
    }

    private void handleMsgAck(JsonObject payload) {
        try {
            String messageId = payload.get("messageId").getAsString();
            String status = payload.get("status").getAsString();
            messageRepository.updateMessageStatus(messageId, status);
        } catch (Exception e) {
            Logger.e(TAG, "Error handling ACK: " + e.getMessage());
        }
    }

    private void handleKeyResponse(JsonObject payload) {
        try {
            String userId = payload.get("userId").getAsString();
            String username = payload.has("username") ? payload.get("username").getAsString() : userId;
            String rsaPublicKeyPEM = payload.get("rsaPublicKeyPEM").getAsString();

            // Store B's public key in the local users table
            User user = userRepository.getUser(userId);
            if (user == null) {
                user = new User();
                user.setId(userId);
            }
            user.setUsername(username);
            user.setDisplayName(username);
            user.setRsaPublicKey(rsaPublicKeyPEM);
            userRepository.insertUser(user);
            Logger.i(TAG, "Cached public key for user: " + username + " (" + userId + ")");
        } catch (Exception e) {
            Logger.e(TAG, "Error handling KEY_RESPONSE: " + e.getMessage());
        }
    }

    private void handlePresence(JsonObject payload, boolean online) {
        try {
            String userId = payload.get("userId").getAsString();
            userRepository.updateOnlineStatus(userId, online);
        } catch (Exception e) {
            Logger.e(TAG, "Error handling presence: " + e.getMessage());
        }
    }

    @Override
    public void onConnected() {
        Logger.i(TAG, "Connected to server");
        // re-authentication is handled statelessly on first message via JWT in authorization header
    }

    @Override
    public void onDisconnected() {
        Logger.w(TAG, "Disconnected from server");
    }

    @Override
    public void onError(String error) {
        Logger.e(TAG, "Network error: " + error);
    }

    @Override
    public void onDestroy() {
        instance = null;
        if (networkThread != null) {
            networkThread.shutdown();
        }
        Logger.i(TAG, "ChatService destroyed");
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
