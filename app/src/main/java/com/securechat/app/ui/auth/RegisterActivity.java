package com.securechat.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.securechat.app.R;
import com.securechat.app.ui.common.BaseActivity;
import com.securechat.app.ui.common.ViewModelFactory;
import com.securechat.app.ui.home.HomeActivity;

/**
 * Register screen.
 * Per spec §3.5 Screen 3 — password strength indicator, terms checkbox, RSA key generation.
 */
public class RegisterActivity extends BaseActivity {

    private AuthViewModel viewModel;
    private TextInputEditText usernameInput, emailInput, passwordInput, confirmPasswordInput;
    private TextInputLayout usernameLayout, emailLayout, passwordLayout, confirmPasswordLayout;
    private MaterialButton registerButton;
    private MaterialCheckBox termsCheckbox;
    private ProgressBar loadingProgress;
    private TextView errorText, strengthLabel;
    private View strengthBar1, strengthBar2, strengthBar3, strengthBar4;

    private static final int[] STRENGTH_COLORS = {
            0xFF2A2A38, // empty — border color
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        viewModel = new ViewModelProvider(this, new ViewModelFactory(this))
                .get(AuthViewModel.class);

        bindViews();
        setupListeners();
    }

    private void bindViews() {
        usernameInput = findViewById(R.id.usernameInput);
        emailInput = findViewById(R.id.emailInput);
        passwordInput = findViewById(R.id.passwordInput);
        confirmPasswordInput = findViewById(R.id.confirmPasswordInput);
        usernameLayout = findViewById(R.id.usernameLayout);
        emailLayout = findViewById(R.id.emailLayout);
        passwordLayout = findViewById(R.id.passwordLayout);
        confirmPasswordLayout = findViewById(R.id.confirmPasswordLayout);
        registerButton = findViewById(R.id.registerButton);
        termsCheckbox = findViewById(R.id.termsCheckbox);
        loadingProgress = findViewById(R.id.loadingProgress);
        errorText = findViewById(R.id.errorText);
        strengthLabel = findViewById(R.id.strengthLabel);
        strengthBar1 = findViewById(R.id.strengthBar1);
        strengthBar2 = findViewById(R.id.strengthBar2);
        strengthBar3 = findViewById(R.id.strengthBar3);
        strengthBar4 = findViewById(R.id.strengthBar4);
    }

    private void setupListeners() {
        // Back button
        findViewById(R.id.backButton).setOnClickListener(v -> {
            finish();
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });

        // Password strength indicator
        passwordInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updatePasswordStrength(s.toString().toCharArray());
            }
        });

        // Register button
        registerButton.setOnClickListener(v -> attemptRegister());

        // Error observation
        viewModel.getErrorLiveData().observe(this, error -> {
            if (error != null) {
                errorText.setText(error);
                errorText.setVisibility(View.VISIBLE);
            } else {
                errorText.setVisibility(View.GONE);
            }
        });
    }

    private void attemptRegister() {
        String username = usernameInput.getText() != null ? usernameInput.getText().toString().trim() : "";
        String email = emailInput.getText() != null ? emailInput.getText().toString().trim() : "";
        char[] password = getPasswordChars(passwordInput);
        char[] confirmPassword = getPasswordChars(confirmPasswordInput);
        boolean termsAccepted = termsCheckbox.isChecked();

        errorText.setVisibility(View.GONE);

        viewModel.register(username, email, password, confirmPassword, termsAccepted)
                .observe(this, result -> {
                    setLoadingState(false);

                    if (result.isSuccess()) {
                        Intent intent = new Intent(this, HomeActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();
                    } else {
                        errorText.setText(result.getError());
                        errorText.setVisibility(View.VISIBLE);
                    }
                });

        setLoadingState(true);
    }

    /**
     * Updates the password strength indicator (4 segments + label).
     * Per spec: length≥8=1pt, uppercase=1pt, number=1pt, special=1pt.
     */
    private void updatePasswordStrength(char[] password) {
        int strength = viewModel.getPasswordStrength(password);

        int borderColor = getColor(R.color.border);
        int[] colors = {
                getColor(R.color.strength_weak),
                getColor(R.color.strength_fair),
                getColor(R.color.strength_good),
                getColor(R.color.strength_strong)
        };
        String[] labels = {"Weak", "Fair", "Good", "Strong"};

        View[] bars = {strengthBar1, strengthBar2, strengthBar3, strengthBar4};

        for (int i = 0; i < bars.length; i++) {
            if (i < strength) {
                bars[i].setBackgroundColor(colors[Math.min(strength - 1, colors.length - 1)]);
            } else {
                bars[i].setBackgroundColor(borderColor);
            }
        }

        if (strength > 0 && strength <= labels.length) {
            strengthLabel.setText(labels[strength - 1]);
            strengthLabel.setTextColor(colors[strength - 1]);
        } else {
            strengthLabel.setText("");
        }
    }

    private void setLoadingState(boolean loading) {
        registerButton.setEnabled(!loading);
        registerButton.setText(loading ? "" : getString(R.string.action_register));
        loadingProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private char[] getPasswordChars(TextInputEditText editText) {
        if (editText.getText() == null || editText.getText().length() == 0) {
            return new char[0];
        }
        char[] chars = new char[editText.getText().length()];
        editText.getText().getChars(0, editText.getText().length(), chars, 0);
        return chars;
    }
}
