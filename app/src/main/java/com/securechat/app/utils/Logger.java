package com.securechat.app.utils;

import android.util.Log;

import com.securechat.app.BuildConfig;

/**
 * Logging wrapper for SecureChat.
 *
 * SECURITY RULES:
 * - NEVER log message content, passwords, keys, tokens, or personal data.
 * - NEVER log IP addresses or device identifiers in production.
 * - Only log: connection events, auth events (no usernames), error codes.
 * - Debug logs are stripped in release builds.
 */
public final class Logger {

    private static final String APP_TAG = "SecureChat";

    private Logger() {}

    /** Debug level — stripped in release builds. */
    public static void d(String tag, String message) {
        if (BuildConfig.DEBUG) {
            Log.d(APP_TAG + "." + tag, message);
        }
    }

    /** Info level — connection events, lifecycle events. */
    public static void i(String tag, String message) {
        Log.i(APP_TAG + "." + tag, message);
    }

    /** Warning level — recoverable errors, degraded performance. */
    public static void w(String tag, String message) {
        Log.w(APP_TAG + "." + tag, message);
    }

    /** Error level — unrecoverable errors, security events. */
    public static void e(String tag, String message) {
        Log.e(APP_TAG + "." + tag, message);
    }

    /** Error level with throwable — for exception logging. */
    public static void e(String tag, String message, Throwable throwable) {
        Log.e(APP_TAG + "." + tag, message, throwable);
    }
}
