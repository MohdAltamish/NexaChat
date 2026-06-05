package com.securechat.app.data.model;

/**
 * Session data model.
 * Maps to the 'sessions' collection in MongoDB.
 * Per spec §4.6 — stores JWT token hash (NEVER the token itself) and device info.
 */
public class Session {

    private String id;
    private String userId;
    private String jwtTokenHash; // SHA-256 of JWT — NEVER store token text in DB
    private String deviceInfo;
    private String ipAddress;
    private long createdAt;
    private long expiresAt;
    private long lastActiveAt;
    private boolean isRevoked;

    public Session() {
        this.isRevoked = false;
    }

    // Getters and setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getJwtTokenHash() { return jwtTokenHash; }
    public void setJwtTokenHash(String jwtTokenHash) { this.jwtTokenHash = jwtTokenHash; }

    public String getDeviceInfo() { return deviceInfo; }
    public void setDeviceInfo(String deviceInfo) { this.deviceInfo = deviceInfo; }

    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public long getExpiresAt() { return expiresAt; }
    public void setExpiresAt(long expiresAt) { this.expiresAt = expiresAt; }

    public long getLastActiveAt() { return lastActiveAt; }
    public void setLastActiveAt(long lastActiveAt) { this.lastActiveAt = lastActiveAt; }

    public boolean isRevoked() { return isRevoked; }
    public void setRevoked(boolean revoked) { isRevoked = revoked; }
}
