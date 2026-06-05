package com.securechat.app.data.repository;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.JsonObject;
import com.securechat.app.crypto.KeyStoreManager;
import com.securechat.app.crypto.PasswordHasher;
import com.securechat.app.crypto.RSAKeyManager;
import com.securechat.app.data.local.AppDatabase;
import com.securechat.app.data.model.User;
import com.securechat.app.network.MessageProtocol;
import com.securechat.app.network.NetworkThread;
import com.securechat.app.network.SocketClient;
import com.securechat.app.utils.Constants;
import com.securechat.app.utils.Logger;

/**
 * Repository for authentication operations.
 * Coordinates between SocketClient, crypto layer, and local storage.
 *
 * SECURITY:
 * - Passwords are SHA-256 hashed client-side before transmission.
 * - char[] is wiped from memory immediately after hashing.
 * - JWT tokens are stored in EncryptedSharedPreferences.
 * - RSA keypair is generated in Android Keystore on registration.
 */
public class AuthRepository {

    private static final String TAG = "AuthRepository";

    private final AppDatabase database;
    private final SocketClient socketClient;
    private final Context context;

    private final MutableLiveData<AuthResult> authResultLiveData = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loadingLiveData = new MutableLiveData<>(false);

    public AuthRepository(Context context) {
        this.context = context.getApplicationContext();
        this.database = AppDatabase.getInstance(this.context);
        this.socketClient = new SocketClient(Constants.getServerHost(this.context),
                Constants.getServerPort(this.context));
    }

    /**
     * Attempts to log in with the given credentials.
     * The password char[] is wiped from memory after hashing.
     *
     * @param username The username
     * @param password The password (will be wiped after use)
     * @return LiveData that emits the auth result
     */
    public LiveData<AuthResult> login(String username, char[] password) {
        loadingLiveData.setValue(true);

        new Thread(() -> {
            try {
                // Hash password client-side (SHA-256) — char[] is wiped inside hashForTransmission
                String passwordHash = PasswordHasher.hashForTransmission(password);

                // Connect and send login message
                socketClient.connect();
                String loginMessage = MessageProtocol.createLoginMessage(username, passwordHash);
                socketClient.send(loginMessage);

                // Read response
                String response = socketClient.receive();
                if (response != null) {
                    JsonObject envelope = MessageProtocol.parseMessage(response);
                    String type = MessageProtocol.getType(envelope);
                    JsonObject payload = MessageProtocol.getPayload(envelope);

                    if (MessageProtocol.AUTH_SUCCESS.equals(type) && payload != null) {
                        // Store session data securely
                        String jwt = payload.get("jwt").getAsString();
                        String userId = payload.get("userId").getAsString();

                        KeyStoreManager.putString(KeyStoreManager.KEY_JWT_TOKEN, jwt);
                        KeyStoreManager.putString(KeyStoreManager.KEY_USER_ID, userId);
                        KeyStoreManager.putString(KeyStoreManager.KEY_USERNAME, username);

                        authResultLiveData.postValue(new AuthResult(true, userId, null));
                    } else if (MessageProtocol.AUTH_FAILURE.equals(type) && payload != null) {
                        String error = payload.get("error").getAsString();
                        authResultLiveData.postValue(new AuthResult(false, null, error));
                    } else {
                        authResultLiveData.postValue(
                                new AuthResult(false, null, "Unexpected server response"));
                    }
                } else {
                    authResultLiveData.postValue(
                            new AuthResult(false, null, "No response from server"));
                }
            } catch (Exception e) {
                Logger.e(TAG, "Login failed: " + e.getMessage());
                authResultLiveData.postValue(
                        new AuthResult(false, null, "Connection failed: " + e.getMessage()));
            } finally {
                loadingLiveData.postValue(false);
                socketClient.disconnect();
            }
        }, "LoginThread").start();

        return authResultLiveData;
    }

    /**
     * Registers a new user account.
     * Generates an RSA keypair in Android Keystore and uploads the public key.
     *
     * @param username The desired username
     * @param email    The email address
     * @param password The password (will be wiped after use)
     * @return LiveData that emits the auth result
     */
    public LiveData<AuthResult> register(String username, String email, char[] password) {
        loadingLiveData.setValue(true);

        new Thread(() -> {
            try {
                // Save the username first so KeyStoreManager has it for the RSA KeyStore alias
                KeyStoreManager.putString(KeyStoreManager.KEY_USERNAME, username);

                // Generate RSA keypair in Android Keystore (if not already done)
                if (!RSAKeyManager.keyPairExists()) {
                    RSAKeyManager.generateKeyPairInKeystore();
                }
                String publicKeyPEM = RSAKeyManager.getPublicKeyPEM();

                // Hash password client-side (SHA-256)
                String passwordHash = PasswordHasher.hashForTransmission(password);

                // Connect and send register message
                socketClient.connect();
                String registerMessage = MessageProtocol.createRegisterMessage(
                        username, email, passwordHash, publicKeyPEM);
                socketClient.send(registerMessage);

                // Read response
                String response = socketClient.receive();
                if (response != null) {
                    JsonObject envelope = MessageProtocol.parseMessage(response);
                    String type = MessageProtocol.getType(envelope);
                    JsonObject payload = MessageProtocol.getPayload(envelope);

                    if (MessageProtocol.AUTH_SUCCESS.equals(type) && payload != null) {
                        String jwt = payload.get("jwt").getAsString();
                        String userId = payload.get("userId").getAsString();

                        KeyStoreManager.putString(KeyStoreManager.KEY_JWT_TOKEN, jwt);
                        KeyStoreManager.putString(KeyStoreManager.KEY_USER_ID, userId);
                        KeyStoreManager.putString(KeyStoreManager.KEY_USERNAME, username);

                        authResultLiveData.postValue(new AuthResult(true, userId, null));
                    } else if (MessageProtocol.AUTH_FAILURE.equals(type) && payload != null) {
                        KeyStoreManager.remove(KeyStoreManager.KEY_USERNAME);
                        String error = payload.get("error").getAsString();
                        authResultLiveData.postValue(new AuthResult(false, null, error));
                    } else {
                        KeyStoreManager.remove(KeyStoreManager.KEY_USERNAME);
                        authResultLiveData.postValue(
                                new AuthResult(false, null, "Unexpected server response"));
                    }
                } else {
                    KeyStoreManager.remove(KeyStoreManager.KEY_USERNAME);
                    authResultLiveData.postValue(
                            new AuthResult(false, null, "No response from server"));
                }
            } catch (Exception e) {
                KeyStoreManager.remove(KeyStoreManager.KEY_USERNAME);
                Logger.e(TAG, "Registration failed: " + e.getMessage());
                authResultLiveData.postValue(
                        new AuthResult(false, null, "Registration failed: " + e.getMessage()));
            } finally {
                loadingLiveData.postValue(false);
                socketClient.disconnect();
            }
        }, "RegisterThread").start();

        return authResultLiveData;
    }

    /**
     * Logs out the user and clears all session data.
     */
    public void logout() {
        KeyStoreManager.clearAll();
    }

    /**
     * Checks if the user has a valid stored session.
     */
    public boolean hasValidSession() {
        return KeyStoreManager.hasValidSession();
    }

    public LiveData<Boolean> getLoadingLiveData() {
        return loadingLiveData;
    }

    /**
     * Result wrapper for authentication operations.
     */
    public static class AuthResult {
        private final boolean success;
        private final String userId;
        private final String error;

        public AuthResult(boolean success, String userId, String error) {
            this.success = success;
            this.userId = userId;
            this.error = error;
        }

        public boolean isSuccess() { return success; }
        public String getUserId() { return userId; }
        public String getError() { return error; }
    }
}
