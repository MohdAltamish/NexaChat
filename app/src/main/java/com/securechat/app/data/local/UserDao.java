package com.securechat.app.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.securechat.app.data.model.User;

import java.util.List;

/**
 * Data Access Object for users.
 * All queries use Room's parameterized @Query annotations.
 * NEVER concatenate user input into SQL strings.
 */
@Dao
public interface UserDao {

    @Query("SELECT * FROM users WHERE id = :userId")
    User getUserById(String userId);

    @Query("SELECT * FROM users WHERE id = :userId")
    LiveData<User> getUserByIdLive(String userId);

    @Query("SELECT * FROM users WHERE username = :username")
    User getUserByUsername(String username);

    @Query("SELECT * FROM users WHERE username = :username")
    LiveData<User> getUserByUsernameLive(String username);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertUser(User user);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertUsers(List<User> users);

    @Query("UPDATE users SET isOnline = :online, lastSeen = :lastSeen WHERE id = :userId")
    void updateOnlineStatus(String userId, boolean online, long lastSeen);

    @Query("SELECT * FROM users WHERE username LIKE '%' || :query || '%' OR displayName LIKE '%' || :query || '%'")
    List<User> searchUsers(String query);

    @Query("SELECT * FROM users WHERE isOnline = 1")
    List<User> getOnlineUsers();

    @Query("SELECT rsaPublicKey FROM users WHERE id = :userId")
    String getPublicKey(String userId);
}
