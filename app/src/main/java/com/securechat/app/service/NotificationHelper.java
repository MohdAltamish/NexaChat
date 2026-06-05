package com.securechat.app.service;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;

import com.securechat.app.R;
import com.securechat.app.SecureChatApplication;
import com.securechat.app.ui.chat.ChatActivity;
import com.securechat.app.utils.Constants;

/**
 * Helper for building and showing message notifications.
 * SECURITY: Notification content shows '🔒 Encrypted message' — NEVER plaintext.
 */
public final class NotificationHelper {

    private static int notificationIdCounter = 100;

    private NotificationHelper() {}

    /**
     * Shows a notification for an incoming message.
     * Content always shows encrypted placeholder — never the decrypted text.
     *
     * @param context        Application context
     * @param senderName     The sender's display name
     * @param conversationId The conversation ID (for navigation)
     */
    public static void showMessageNotification(Context context, String senderName,
                                                 String conversationId) {
        Intent intent = new Intent(context, ChatActivity.class);
        intent.putExtra(Constants.EXTRA_CONVERSATION_ID, conversationId);
        intent.putExtra(Constants.EXTRA_DISPLAY_NAME, senderName);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(
                context, SecureChatApplication.CHANNEL_MESSAGES)
                .setSmallIcon(R.drawable.ic_lock)
                .setContentTitle(senderName)
                .setContentText(context.getString(R.string.encrypted_preview))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build();

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(notificationIdCounter++, notification);
        }
    }
}
