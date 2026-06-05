package com.securechat.app.network;

import com.securechat.app.utils.Logger;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Manages the TLS socket connection to the SecureChat server.
 *
 * RULES:
 * - All I/O runs on background threads (NEVER on main thread)
 * - Uses SSLSocket with TLS 1.2+ only
 * - Certificate pinning is enforced via TLSConfig
 * - JSON messages are delimited by newlines
 */
public class SocketClient {

    private static final String TAG = "SocketClient";

    private SSLSocket socket;
    private BufferedReader reader;
    private BufferedWriter writer;
    private volatile boolean connected = false;

    private final String host;
    private final int port;

    /**
     * Creates a new socket client targeting the specified server.
     *
     * @param host Server hostname (loaded from config, NEVER hardcoded)
     * @param port Server port (default 8443)
     */
    public SocketClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Establishes a TLS connection to the server.
     * Verifies TLS version and configures the socket for secure communication.
     *
     * MUST be called from a background thread.
     *
     * @throws IOException if connection fails
     * @throws SecurityException if TLS configuration fails
     */
    public synchronized void connect() throws IOException {
        if (connected) {
            Logger.d(TAG, "Already connected, skipping");
            return;
        }

        SSLSocketFactory factory = TLSConfig.createSocketFactory();
        socket = (SSLSocket) factory.createSocket(host, port);

        // Configure TLS versions (only 1.2 and 1.3)
        TLSConfig.configureSocket(socket);

        // Perform TLS handshake
        socket.startHandshake();

        // Set up I/O streams
        reader = new BufferedReader(new InputStreamReader(
                socket.getInputStream(), StandardCharsets.UTF_8));
        writer = new BufferedWriter(new OutputStreamWriter(
                socket.getOutputStream(), StandardCharsets.UTF_8));

        connected = true;
        Logger.i(TAG, "Connected to server");
    }

    /**
     * Sends a JSON message to the server.
     * The message should already include the newline delimiter.
     *
     * MUST be called from a background thread.
     *
     * @param message The JSON message string (with trailing newline)
     * @throws IOException if the send fails
     */
    public synchronized void send(String message) throws IOException {
        if (!connected || writer == null) {
            throw new IOException("Not connected to server");
        }

        writer.write(message);
        writer.flush();
    }

    /**
     * Reads a single JSON line from the server (blocking).
     * Blocks until a complete line is received or the connection is closed.
     *
     * MUST be called from a background thread.
     *
     * @return The JSON line (without newline), or null if connection closed
     * @throws IOException if the read fails
     */
    public String receive() throws IOException {
        if (!connected || reader == null) {
            throw new IOException("Not connected to server");
        }

        return reader.readLine();
    }

    /**
     * Closes the socket connection and cleans up resources.
     */
    public synchronized void disconnect() {
        connected = false;

        try {
            if (writer != null) {
                writer.close();
                writer = null;
            }
        } catch (IOException e) {
            Logger.w(TAG, "Error closing writer: " + e.getMessage());
        }

        try {
            if (reader != null) {
                reader.close();
                reader = null;
            }
        } catch (IOException e) {
            Logger.w(TAG, "Error closing reader: " + e.getMessage());
        }

        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
                socket = null;
            }
        } catch (IOException e) {
            Logger.w(TAG, "Error closing socket: " + e.getMessage());
        }

        Logger.i(TAG, "Disconnected from server");
    }

    /**
     * Returns whether the socket is currently connected.
     */
    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }
}
