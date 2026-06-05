package com.securechat.app.utils;

import java.util.regex.Pattern;

/**
 * Input validation utilities for SecureChat.
 * All user input MUST be validated before use.
 */
public final class Validator {

    private Validator() {}

    /** Username: 3-30 chars, alphanumeric + underscores only. */
    private static final Pattern USERNAME_PATTERN =
            Pattern.compile("^[a-zA-Z0-9_]{3,30}$");

    /** Email: basic email format validation. */
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /** Minimum password length. */
    private static final int MIN_PASSWORD_LENGTH = 8;

    /**
     * Validates a username against the allowed pattern.
     *
     * @param username The username to validate
     * @return null if valid, or an error message string
     */
    public static String validateUsername(String username) {
        if (username == null || username.isEmpty()) {
            return "Username is required";
        }
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            return "Username must be 3–30 characters (letters, numbers, underscores)";
        }
        return null;
    }

    /**
     * Validates an email address format.
     *
     * @param email The email to validate
     * @return null if valid, or an error message string
     */
    public static String validateEmail(String email) {
        if (email == null || email.isEmpty()) {
            return "Email is required";
        }
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return "Enter a valid email address";
        }
        return null;
    }

    /**
     * Validates a password meets minimum requirements.
     *
     * @param password The password as char array
     * @return null if valid, or an error message string
     */
    public static String validatePassword(char[] password) {
        if (password == null || password.length == 0) {
            return "Password is required";
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            return "Password must be at least 8 characters";
        }
        return null;
    }

    /**
     * Checks if two passwords match.
     *
     * @param password        The password
     * @param confirmPassword The confirmation password
     * @return null if matching, or an error message string
     */
    public static String validatePasswordMatch(char[] password, char[] confirmPassword) {
        if (password == null || confirmPassword == null) {
            return "Passwords are required";
        }
        if (password.length != confirmPassword.length) {
            return "Passwords do not match";
        }
        for (int i = 0; i < password.length; i++) {
            if (password[i] != confirmPassword[i]) {
                return "Passwords do not match";
            }
        }
        return null;
    }

    /**
     * Calculates password strength on a 0-4 scale.
     * Per spec §3.5 Screen 3: length≥8=1pt, uppercase=1pt, number=1pt, special=1pt.
     *
     * @param password The password to evaluate
     * @return Strength score 0-4
     */
    public static int calculatePasswordStrength(char[] password) {
        if (password == null) return 0;

        int score = 0;
        if (password.length >= 8) score++;

        boolean hasUppercase = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;

        for (char c : password) {
            if (Character.isUpperCase(c)) hasUppercase = true;
            else if (Character.isDigit(c)) hasDigit = true;
            else if (!Character.isLetterOrDigit(c)) hasSpecial = true;
        }

        if (hasUppercase) score++;
        if (hasDigit) score++;
        if (hasSpecial) score++;

        return score;
    }
}
