package com.securechat.app.data.model;

/**
 * Public key record data model.
 * Maps to the 'public_keys' collection in MongoDB.
 * Per spec §4.7 — stores RSA public keys with fingerprints for verification.
 */
public class PublicKeyRecord {

    private String id;
    private String userId;
    private String rsaPublicKeyPEM;
    private String keyFingerprint; // SHA-256 of public key bytes, hex-encoded
    private String algorithm;      // RSA-2048 or X25519
    private long uploadedAt;
    private boolean isActive;

    public PublicKeyRecord() {
        this.algorithm = "RSA-2048";
        this.isActive = true;
    }

    // Getters and setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getRsaPublicKeyPEM() { return rsaPublicKeyPEM; }
    public void setRsaPublicKeyPEM(String rsaPublicKeyPEM) { this.rsaPublicKeyPEM = rsaPublicKeyPEM; }

    public String getKeyFingerprint() { return keyFingerprint; }
    public void setKeyFingerprint(String keyFingerprint) { this.keyFingerprint = keyFingerprint; }

    public String getAlgorithm() { return algorithm; }
    public void setAlgorithm(String algorithm) { this.algorithm = algorithm; }

    public long getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(long uploadedAt) { this.uploadedAt = uploadedAt; }

    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
