package com.securechat.app.utils;

import android.content.Context;

import com.securechat.app.BuildConfig;

/**
 * Application-wide constants.
 * Server host/port are loaded from BuildConfig (set via secrets.properties).
 * NEVER hardcode server addresses directly in source code.
 */
public final class Constants {

    private Constants() {}

    /** Default server port for TLS connections. */
    public static final int DEFAULT_SERVER_PORT = 8443;

    /** Intent extra keys */
    public static final String EXTRA_CONVERSATION_ID = "extra_conversation_id";
    public static final String EXTRA_USER_ID = "extra_user_id";
    public static final String EXTRA_USERNAME = "extra_username";
    public static final String EXTRA_DISPLAY_NAME = "extra_display_name";

    /** Max failed login attempts before lockout. */
    public static final int MAX_LOGIN_ATTEMPTS = 5;

    /** Lockout duration after max failed attempts (15 minutes in ms). */
    public static final long LOCKOUT_DURATION_MS = 15 * 60 * 1000L;

    /** Message grouping threshold: same sender within 2 minutes. */
    public static final long MESSAGE_GROUP_THRESHOLD_MS = 2 * 60 * 1000L;

    /**
     * Returns the server host from BuildConfig.
     */
    public static String getServerHost(Context context) {
        return BuildConfig.SERVER_HOST;
    }

    /**
     * Returns the server port from BuildConfig.
     */
    public static int getServerPort(Context context) {
        return BuildConfig.SERVER_PORT;
    }
}
