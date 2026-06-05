package com.securechat.app.network;

import android.os.Handler;
import android.os.Looper;

import com.google.gson.JsonObject;
import com.securechat.app.utils.Logger;

import java.io.IOException;

/**
 * Background thread that manages the persistent socket connection.
 * Runs a blocking read loop to receive messages from the server.
 * On disconnect, uses RetryPolicy for exponential backoff reconnection.
 *
 * RULES:
 * - NEVER run network I/O on the main thread
 * - Callbacks are dispatched to the main thread via Handler
 * - On reconnect: re-authenticate + fetch missed messages
 */
public class NetworkThread extends Thread {

    private static final String TAG = "NetworkThread";

    private final SocketClient socketClient;
    private final RetryPolicy retryPolicy;
    private final Handler mainHandler;
    private volatile boolean running = false;

    private MessageListener listener;
    private String jwtToken;

    /**
     * Callback interface for receiving network events on the main thread.
     */
    public interface MessageListener {
        /** Called when a message is received from the server. */
        void onMessageReceived(JsonObject envelope);

        /** Called when the connection is established. */
        void onConnected();

        /** Called when the connection is lost. */
        void onDisconnected();

        /** Called when a connection error occurs. */
        void onError(String error);
    }

    public NetworkThread(SocketClient socketClient) {
        super("SecureChat-NetworkThread");
        this.socketClient = socketClient;
        this.retryPolicy = new RetryPolicy();
        this.mainHandler = new Handler(Looper.getMainLooper());
        setDaemon(true);
    }

    public void setListener(MessageListener listener) {
        this.listener = listener;
    }

    public void setJwtToken(String jwtToken) {
        this.jwtToken = jwtToken;
    }

    @Override
    public void run() {
        running = true;
        Logger.i(TAG, "Network thread started");

        while (running) {
            try {
                // Connect to server
                socketClient.connect();
                retryPolicy.reset();
                notifyConnected();

                // Blocking read loop — reads JSON lines until disconnect
                String line;
                while (running && (line = socketClient.receive()) != null) {
                    try {
                        JsonObject envelope = MessageProtocol.parseMessage(line);
                        notifyMessageReceived(envelope);
                    } catch (Exception e) {
                        Logger.e(TAG, "Failed to parse message: " + e.getMessage());
                        // Don't crash the thread — skip malformed messages
                    }
                }

                // Connection closed gracefully
                if (running) {
                    Logger.w(TAG, "Server closed connection");
                    notifyDisconnected();
                }

            } catch (IOException e) {
                Logger.e(TAG, "Connection error: " + e.getMessage());
                notifyError(e.getMessage());
            }

            // Disconnect and retry if still running
            socketClient.disconnect();

            if (running && retryPolicy.shouldRetry()) {
                long delay = retryPolicy.getNextDelay();
                Logger.i(TAG, "Reconnecting in " + delay + "ms (attempt " +
                        retryPolicy.getAttemptCount() + ")");
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            } else if (running) {
                Logger.e(TAG, "Max retries reached, stopping network thread");
                notifyError("Max reconnection attempts reached");
                break;
            }
        }

        Logger.i(TAG, "Network thread stopped");
    }

    /**
     * Sends a message to the server (from any thread).
     *
     * @param message The JSON message string to send
     */
    public void sendMessage(String message) {
        if (!socketClient.isConnected()) {
            Logger.w(TAG, "Cannot send — not connected");
            return;
        }

        // Run the send on this thread's context (or a dedicated write thread)
        new Thread(() -> {
            try {
                socketClient.send(message);
            } catch (IOException e) {
                Logger.e(TAG, "Send failed: " + e.getMessage());
                notifyError("Send failed: " + e.getMessage());
            }
        }, "SendThread").start();
    }

    /**
     * Stops the network thread and disconnects.
     */
    public void shutdown() {
        running = false;
        socketClient.disconnect();
        interrupt();
    }

    public boolean isRunning() {
        return running;
    }

    // === Main thread callbacks ===

    private void notifyMessageReceived(JsonObject envelope) {
        if (listener != null) {
            mainHandler.post(() -> listener.onMessageReceived(envelope));
        }
    }

    private void notifyConnected() {
        if (listener != null) {
            mainHandler.post(() -> listener.onConnected());
        }
    }

    private void notifyDisconnected() {
        if (listener != null) {
            mainHandler.post(() -> listener.onDisconnected());
        }
    }

    private void notifyError(String error) {
        if (listener != null) {
            mainHandler.post(() -> listener.onError(error));
        }
    }
}
