package com.securechat.app.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.lifecycle.ViewModelProvider;

import com.securechat.app.R;
import com.securechat.app.crypto.KeyStoreManager;
import com.securechat.app.ui.auth.LoginActivity;
import com.securechat.app.ui.common.BaseActivity;
import com.securechat.app.ui.common.ViewModelFactory;

/**
 * Profile / Settings screen.
 * Per spec §3.5 Screen 6 — avatar, display name, settings sections, logout.
 */
public class ProfileActivity extends BaseActivity {

    private ProfileViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        viewModel = new ViewModelProvider(this, new ViewModelFactory(this))
                .get(ProfileViewModel.class);

        setupViews();
        observeViewModel();
    }

    private void setupViews() {
        // Back button
        findViewById(R.id.backButton).setOnClickListener(v -> finish());

        // Logout button
        findViewById(R.id.logoutButton).setOnClickListener(v -> {
            KeyStoreManager.clearAll();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    private void observeViewModel() {
        viewModel.getDisplayNameLiveData().observe(this, name -> {
            TextView displayName = findViewById(R.id.displayName);
            displayName.setText(name);

            TextView avatar = findViewById(R.id.avatarText);
            if (name != null && !name.isEmpty()) {
                avatar.setText(String.valueOf(name.charAt(0)).toUpperCase());
            }
        });

        viewModel.getUsernameLiveData().observe(this, username -> {
            TextView usernameView = findViewById(R.id.username);
            usernameView.setText(username);
        });
    }
}
