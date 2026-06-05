package com.securechat.app.data.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * User data model.
 * Maps to the 'users' collection in MongoDB and local Room cache.
 * Per spec §4.2 — contains profile info and security settings.
 */
@Entity(tableName = "users")
public class User {

    @PrimaryKey
    @NonNull
    private String id;

    private String username;
    private String email;
    private String displayName;
    private String bio;
    private String profilePictureUrl;
    private String rsaPublicKey;
    private boolean isOnline;
    private long lastSeen;
    private long createdAt;

    // Settings
    private boolean readReceipts;
    private String lastSeenVisibility; // everyone, contacts, nobody
    private String profilePhotoVisibility;

    public User() {
        this.readReceipts = true;
        this.lastSeenVisibility = "everyone";
        this.profilePhotoVisibility = "everyone";
    }

    // Getters and setters
    @NonNull
    public String getId() { return id; }
    public void setId(@NonNull String id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }

    public String getProfilePictureUrl() { return profilePictureUrl; }
    public void setProfilePictureUrl(String profilePictureUrl) { this.profilePictureUrl = profilePictureUrl; }

    public String getRsaPublicKey() { return rsaPublicKey; }
    public void setRsaPublicKey(String rsaPublicKey) { this.rsaPublicKey = rsaPublicKey; }

    public boolean isOnline() { return isOnline; }
    public void setOnline(boolean online) { isOnline = online; }

    public long getLastSeen() { return lastSeen; }
    public void setLastSeen(long lastSeen) { this.lastSeen = lastSeen; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public boolean isReadReceipts() { return readReceipts; }
    public void setReadReceipts(boolean readReceipts) { this.readReceipts = readReceipts; }

    public String getLastSeenVisibility() { return lastSeenVisibility; }
    public void setLastSeenVisibility(String lastSeenVisibility) { this.lastSeenVisibility = lastSeenVisibility; }

    public String getProfilePhotoVisibility() { return profilePhotoVisibility; }
    public void setProfilePhotoVisibility(String profilePhotoVisibility) { this.profilePhotoVisibility = profilePhotoVisibility; }

    /**
     * Returns the display name, falling back to username.
     */
    public String getDisplayOrUsername() {
        if (displayName != null && !displayName.isEmpty()) {
            return displayName;
        }
        return username;
    }

    /**
     * Returns the first character of the display name (for avatar placeholder).
     */
    public String getAvatarInitial() {
        String name = getDisplayOrUsername();
        if (name != null && !name.isEmpty()) {
            return String.valueOf(name.charAt(0)).toUpperCase();
        }
        return "?";
    }
}
