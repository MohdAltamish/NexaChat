package com.securechat.app.utils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Date and time formatting utilities for chat messages and conversation list.
 */
public final class DateUtils {

    private DateUtils() {}

    private static final SimpleDateFormat TIME_FORMAT =
            new SimpleDateFormat("HH:mm", Locale.getDefault());
    private static final SimpleDateFormat DATE_FORMAT =
            new SimpleDateFormat("EEE d MMM", Locale.getDefault());
    private static final SimpleDateFormat FULL_DATE_FORMAT =
            new SimpleDateFormat("d MMM yyyy", Locale.getDefault());

    /**
     * Formats a timestamp for display in a message bubble.
     * Shows time only (e.g., "14:23").
     */
    public static String formatMessageTime(long timestamp) {
        return TIME_FORMAT.format(new Date(timestamp));
    }

    /**
     * Formats a timestamp for the conversation list.
     * - Today: show time (e.g., "14:23")
     * - Yesterday: "Yesterday"
     * - This week: day name (e.g., "Mon")
     * - Older: date (e.g., "12 Jun")
     */
    public static String formatConversationTime(long timestamp) {
        Calendar now = Calendar.getInstance();
        Calendar messageTime = Calendar.getInstance();
        messageTime.setTimeInMillis(timestamp);

        if (isSameDay(now, messageTime)) {
            return TIME_FORMAT.format(new Date(timestamp));
        }

        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);
        if (isSameDay(yesterday, messageTime)) {
            return "Yesterday";
        }

        long diffDays = TimeUnit.MILLISECONDS.toDays(
                now.getTimeInMillis() - messageTime.getTimeInMillis());
        if (diffDays < 7) {
            return new SimpleDateFormat("EEE", Locale.getDefault())
                    .format(new Date(timestamp));
        }

        return DATE_FORMAT.format(new Date(timestamp));
    }

    /**
     * Formats a timestamp for the date separator in chat.
     * - Today: "Today"
     * - Yesterday: "Yesterday"
     * - Other: "Mon 12 Jun"
     */
    public static String formatDateSeparator(long timestamp) {
        Calendar now = Calendar.getInstance();
        Calendar messageTime = Calendar.getInstance();
        messageTime.setTimeInMillis(timestamp);

        if (isSameDay(now, messageTime)) {
            return "Today";
        }

        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);
        if (isSameDay(yesterday, messageTime)) {
            return "Yesterday";
        }

        return DATE_FORMAT.format(new Date(timestamp));
    }

    /**
     * Formats "last seen" relative time.
     * - Under 1 min: "just now"
     * - Under 60 min: "Xm ago"
     * - Under 24 hours: "Xh ago"
     * - Older: date
     */
    public static String formatLastSeen(long timestamp) {
        long diff = System.currentTimeMillis() - timestamp;

        if (diff < TimeUnit.MINUTES.toMillis(1)) {
            return "just now";
        }
        if (diff < TimeUnit.HOURS.toMillis(1)) {
            long minutes = TimeUnit.MILLISECONDS.toMinutes(diff);
            return minutes + "m ago";
        }
        if (diff < TimeUnit.DAYS.toMillis(1)) {
            long hours = TimeUnit.MILLISECONDS.toHours(diff);
            return hours + "h ago";
        }
        return FULL_DATE_FORMAT.format(new Date(timestamp));
    }

    /**
     * Checks if two timestamps should be grouped (within 2 minutes, same sender).
     */
    public static boolean shouldGroupMessages(long timestamp1, long timestamp2) {
        return Math.abs(timestamp2 - timestamp1) < Constants.MESSAGE_GROUP_THRESHOLD_MS;
    }

    /**
     * Checks if two calendar instances represent the same day.
     */
    public static boolean isSameDay(Calendar cal1, Calendar cal2) {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR)
                && cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR);
    }

    /**
     * Checks if a timestamp is from a different day than another timestamp.
     */
    public static boolean isDifferentDay(long timestamp1, long timestamp2) {
        Calendar cal1 = Calendar.getInstance();
        cal1.setTimeInMillis(timestamp1);
        Calendar cal2 = Calendar.getInstance();
        cal2.setTimeInMillis(timestamp2);
        return !isSameDay(cal1, cal2);
    }
}
