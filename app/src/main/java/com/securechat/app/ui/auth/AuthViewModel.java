package com.securechat.app.ui.auth;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.securechat.app.data.repository.AuthRepository;
import com.securechat.app.utils.Validator;

/**
 * ViewModel for authentication screens (Login + Register).
 * Holds UI state and delegates to AuthRepository.
 */
public class AuthViewModel extends ViewModel {

    private final AuthRepository authRepository;
    private final MutableLiveData<String> errorLiveData = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loadingLiveData = new MutableLiveData<>(false);
    private int failedAttempts = 0;
    private long lockedUntil = 0;

    public AuthViewModel(Context context) {
        this.authRepository = new AuthRepository(context);
    }

    /**
     * Attempts login after input validation.
     */
    public LiveData<AuthRepository.AuthResult> login(String username, char[] password) {
        // Check lockout
        if (isLockedOut()) {
            long remaining = (lockedUntil - System.currentTimeMillis()) / 1000;
            errorLiveData.setValue("Too many attempts. Try again in " +
                    (remaining / 60) + "m " + (remaining % 60) + "s");
            return new MutableLiveData<>();
        }

        // Validate input
        String usernameError = Validator.validateUsername(username);
        if (usernameError != null) {
            errorLiveData.setValue(usernameError);
            return new MutableLiveData<>();
        }

        String passwordError = Validator.validatePassword(password);
        if (passwordError != null) {
            errorLiveData.setValue(passwordError);
            return new MutableLiveData<>();
        }

        loadingLiveData.setValue(true);
        return authRepository.login(username, password);
    }

    /**
     * Attempts registration after input validation.
     */
    public LiveData<AuthRepository.AuthResult> register(String username, String email,
                                                         char[] password, char[] confirmPassword,
                                                         boolean termsAccepted) {
        // Validate all inputs
        String usernameError = Validator.validateUsername(username);
        if (usernameError != null) {
            errorLiveData.setValue(usernameError);
            return new MutableLiveData<>();
        }

        String emailError = Validator.validateEmail(email);
        if (emailError != null) {
            errorLiveData.setValue(emailError);
            return new MutableLiveData<>();
        }

        String passwordError = Validator.validatePassword(password);
        if (passwordError != null) {
            errorLiveData.setValue(passwordError);
            return new MutableLiveData<>();
        }

        String matchError = Validator.validatePasswordMatch(password, confirmPassword);
        if (matchError != null) {
            errorLiveData.setValue(matchError);
            return new MutableLiveData<>();
        }

        if (!termsAccepted) {
            errorLiveData.setValue("You must agree to the Privacy Policy");
            return new MutableLiveData<>();
        }

        loadingLiveData.setValue(true);
        return authRepository.register(username, email, password);
    }

    /**
     * Records a failed login attempt and checks for lockout threshold.
     */
    public void recordFailedAttempt() {
        failedAttempts++;
        if (failedAttempts >= 5) {
            lockedUntil = System.currentTimeMillis() + (15 * 60 * 1000L);
        }
    }

    /**
     * Checks if the account is currently locked out.
     */
    public boolean isLockedOut() {
        if (lockedUntil > 0 && System.currentTimeMillis() < lockedUntil) {
            return true;
        }
        if (lockedUntil > 0 && System.currentTimeMillis() >= lockedUntil) {
            // Lockout expired, reset
            lockedUntil = 0;
            failedAttempts = 0;
        }
        return false;
    }

    /**
     * Calculates password strength for the register screen.
     */
    public int getPasswordStrength(char[] password) {
        return Validator.calculatePasswordStrength(password);
    }

    public void logout() {
        authRepository.logout();
    }

    public boolean hasValidSession() {
        return authRepository.hasValidSession();
    }

    public LiveData<String> getErrorLiveData() { return errorLiveData; }
    public LiveData<Boolean> getLoadingLiveData() { return loadingLiveData; }

    public void clearError() { errorLiveData.setValue(null); }
    public void setLoading(boolean loading) { loadingLiveData.setValue(loading); }
}
