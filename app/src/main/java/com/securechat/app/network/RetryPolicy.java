package com.securechat.app.network;

/**
 * Retry policy with exponential backoff for socket reconnection.
 *
 * Backoff sequence: 1s, 2s, 4s, 8s, 16s, 30s (capped).
 * Resets on successful connection.
 */
public final class RetryPolicy {

    private static final long INITIAL_DELAY_MS = 1000L;
    private static final long MAX_DELAY_MS = 30000L;
    private static final double BACKOFF_MULTIPLIER = 2.0;
    private static final int MAX_RETRIES = 20;

    private int attemptCount = 0;
    private long currentDelay = INITIAL_DELAY_MS;

    /**
     * Gets the next delay in milliseconds, then advances the backoff.
     *
     * @return delay in ms before next retry attempt
     */
    public long getNextDelay() {
        long delay = currentDelay;
        attemptCount++;
        currentDelay = Math.min((long) (currentDelay * BACKOFF_MULTIPLIER), MAX_DELAY_MS);
        return delay;
    }

    /**
     * Resets the backoff to initial state.
     * Call this after a successful connection.
     */
    public void reset() {
        attemptCount = 0;
        currentDelay = INITIAL_DELAY_MS;
    }

    /**
     * Whether another retry attempt should be made.
     */
    public boolean shouldRetry() {
        return attemptCount < MAX_RETRIES;
    }

    /**
     * Returns the current attempt count.
     */
    public int getAttemptCount() {
        return attemptCount;
    }
}
