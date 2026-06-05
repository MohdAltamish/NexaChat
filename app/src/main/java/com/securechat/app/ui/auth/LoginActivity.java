package com.securechat.app.ui.auth;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.securechat.app.R;
import com.securechat.app.ui.common.BaseActivity;
import com.securechat.app.ui.common.ViewModelFactory;
import com.securechat.app.ui.home.HomeActivity;

/**
 * Login screen.
 * Per spec §3.5 Screen 2:
 * - Material TextInputLayout fields with icons
 * - Loading state on button
 * - Shake animation on wrong credentials
 * - 5 failed attempts → lockout with countdown
 */
public class LoginActivity extends BaseActivity {

    private AuthViewModel viewModel;

    private TextInputLayout usernameLayout;
    private TextInputLayout passwordLayout;
    private TextInputEditText usernameInput;
    private TextInputEditText passwordInput;
    private MaterialButton loginButton;
    private MaterialButton createAccountButton;
    private ProgressBar loadingProgress;
    private TextView errorText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        // Initialize ViewModel
        viewModel = new ViewModelProvider(this, new ViewModelFactory(this))
                .get(AuthViewModel.class);

        // Bind views
        usernameLayout = findViewById(R.id.usernameLayout);
        passwordLayout = findViewById(R.id.passwordLayout);
        usernameInput = findViewById(R.id.usernameInput);
        passwordInput = findViewById(R.id.passwordInput);
        loginButton = findViewById(R.id.loginButton);
        createAccountButton = findViewById(R.id.createAccountButton);
        loadingProgress = findViewById(R.id.loadingProgress);
        errorText = findViewById(R.id.errorText);

        setupListeners();
        observeViewModel();
    }

    private void setupListeners() {
        loginButton.setOnClickListener(v -> attemptLogin());

        createAccountButton.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });
    }

    private void attemptLogin() {
        String username = usernameInput.getText() != null ?
                usernameInput.getText().toString().trim() : "";
        char[] password = getPasswordChars(passwordInput);

        // Clear previous errors
        usernameLayout.setError(null);
        passwordLayout.setError(null);
        errorText.setVisibility(View.GONE);

        viewModel.login(username, password).observe(this, result -> {
            setLoadingState(false);

            if (result.isSuccess()) {
                // Navigate to Home
                Intent intent = new Intent(this, HomeActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            } else {
                // Show error with shake animation
                viewModel.recordFailedAttempt();
                showError(result.getError());
                playShakeAnimation(usernameLayout);
                playShakeAnimation(passwordLayout);
            }
        });

        setLoadingState(true);
    }

    private void observeViewModel() {
        viewModel.getErrorLiveData().observe(this, error -> {
            if (error != null) {
                showError(error);
            }
        });

        viewModel.getLoadingLiveData().observe(this, loading -> {
            setLoadingState(loading);
        });
    }

    /**
     * Toggles loading state — shows progress, disables button.
     */
    private void setLoadingState(boolean loading) {
        loginButton.setEnabled(!loading);
        loginButton.setText(loading ? "" : getString(R.string.action_sign_in));
        loadingProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        loginButton.setAlpha(loading ? 0.6f : 1.0f);
    }

    /**
     * Shows error message below the form.
     */
    private void showError(String error) {
        errorText.setText(error);
        errorText.setVisibility(View.VISIBLE);
    }

    /**
     * Plays a shake animation on input error.
     * Per spec §7: translateX [0, -8, 8, -8, 8, -4, 4, 0] over 400ms.
     */
    private void playShakeAnimation(View view) {
        ObjectAnimator shaker = ObjectAnimator.ofFloat(view, View.TRANSLATION_X,
                0f, -8f, 8f, -8f, 8f, -4f, 4f, 0f);
        shaker.setDuration(400);
        shaker.start();
    }

    /**
     * Safely extracts password as char[] from an EditText.
     * This avoids creating a String object (which stays in the string pool).
     */
    private char[] getPasswordChars(TextInputEditText editText) {
        if (editText.getText() == null || editText.getText().length() == 0) {
            return new char[0];
        }
        char[] chars = new char[editText.getText().length()];
        editText.getText().getChars(0, editText.getText().length(), chars, 0);
        return chars;
    }
}
