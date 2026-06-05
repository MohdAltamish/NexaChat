package com.securechat.app.data.repository;

import android.content.Context;

import androidx.lifecycle.LiveData;

import com.securechat.app.data.local.AppDatabase;
import com.securechat.app.data.local.UserDao;
import com.securechat.app.data.model.User;
import com.securechat.app.utils.Logger;

import java.util.List;

/**
 * Repository for user data operations.
 * Coordinates between local Room cache and network layer.
 */
public class UserRepository {

    private static final String TAG = "UserRepository";

    private final UserDao userDao;

    public UserRepository(Context context) {
        this.userDao = AppDatabase.getInstance(context.getApplicationContext()).userDao();
    }

    public User getUser(String userId) {
        return userDao.getUserById(userId);
    }

    public User getUserByUsername(String username) {
        return userDao.getUserByUsername(username);
    }

    public LiveData<User> getUserByUsernameLive(String username) {
        return userDao.getUserByUsernameLive(username);
    }

    public void insertUser(User user) {
        new Thread(() -> {
            try {
                userDao.insertUser(user);
            } catch (Exception e) {
                Logger.e(TAG, "Failed to insert user: " + e.getMessage());
            }
        }, "InsertUserThread").start();
    }

    public List<User> searchUsers(String query) {
        return userDao.searchUsers(query);
    }

    public void updateOnlineStatus(String userId, boolean online) {
        new Thread(() -> {
            try {
                userDao.updateOnlineStatus(userId, online,
                        online ? 0 : System.currentTimeMillis());
            } catch (Exception e) {
                Logger.e(TAG, "Failed to update online status: " + e.getMessage());
            }
        }, "UpdateStatusThread").start();
    }

    public String getPublicKey(String userId) {
        return userDao.getPublicKey(userId);
    }
}
