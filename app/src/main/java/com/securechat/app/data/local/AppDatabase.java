package com.securechat.app.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.securechat.app.data.model.Message;
import com.securechat.app.data.model.User;

/**
 * Room database for local message and user caching.
 *
 * WHY ROOM:
 * - Provides instant message loading without waiting for network.
 * - Messages are stored with encrypted payloads (ciphertext, not plaintext).
 * - Decryption happens in-memory when rendering in the UI.
 * - All queries use Room's parameterized @Query annotations — zero SQL concatenation.
 */
@Database(entities = {Message.class, User.class}, version = 1, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    private static volatile AppDatabase INSTANCE;

    public abstract MessageDao messageDao();
    public abstract UserDao userDao();

    /**
     * Returns the singleton database instance.
     * Uses double-checked locking for thread-safe lazy initialization.
     */
    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    "securechat_local.db")
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
