package com.securechat.app;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

/**
 * Application class for SecureChat.
 * Initializes notification channels and global application state.
 * Security: No sensitive data is stored in Application-level singletons.
 */
public class SecureChatApplication extends Application {

    public static final String CHANNEL_MESSAGES = "messages_channel";
    public static final String CHANNEL_SERVICE = "service_channel";

    @Override
    public void onCreate() {
        super.onCreate();
        com.securechat.app.crypto.KeyStoreManager.init(this);
        createNotificationChannels();
    }

    /**
     * Creates notification channels required for Android 8.0+ (API 26+).
     * Two channels: one for message alerts, one for the foreground service.
     */
    private void createNotificationChannels() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;

        // Messages channel — high importance for chat notifications
        NotificationChannel messagesChannel = new NotificationChannel(
                CHANNEL_MESSAGES,
                getString(R.string.notification_channel_messages),
                NotificationManager.IMPORTANCE_HIGH
        );
        messagesChannel.setDescription("Incoming message notifications");
        messagesChannel.enableVibration(true);
        messagesChannel.setShowBadge(true);
        manager.createNotificationChannel(messagesChannel);

        // Service channel — low importance, persistent notification
        NotificationChannel serviceChannel = new NotificationChannel(
                CHANNEL_SERVICE,
                getString(R.string.notification_channel_service),
                NotificationManager.IMPORTANCE_LOW
        );
        serviceChannel.setDescription("Background service for message delivery");
        serviceChannel.setShowBadge(false);
        manager.createNotificationChannel(serviceChannel);
    }
}
