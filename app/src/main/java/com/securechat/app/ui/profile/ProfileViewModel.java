package com.securechat.app.ui.profile;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.securechat.app.crypto.KeyStoreManager;

/**
 * ViewModel for the Profile / Settings screen.
 */
public class ProfileViewModel extends ViewModel {

    private final MutableLiveData<String> displayNameLiveData = new MutableLiveData<>();
    private final MutableLiveData<String> usernameLiveData = new MutableLiveData<>();

    public ProfileViewModel(Context context) {
        // Load from local storage
        String username = KeyStoreManager.getString(KeyStoreManager.KEY_USERNAME, "User");
        usernameLiveData.setValue("@" + username);
        displayNameLiveData.setValue(username);
    }

    public LiveData<String> getDisplayNameLiveData() { return displayNameLiveData; }
    public LiveData<String> getUsernameLiveData() { return usernameLiveData; }
}
