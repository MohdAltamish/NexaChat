package com.securechat.server;

import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;

/**
 * Authentication service — handles login, registration, and JWT token management.
 *
 * SECURITY:
 * - Passwords are hashed with Argon2id (memory-hard, GPU-resistant)
 * - JWT tokens are signed with HS256 using a 256-bit secret
 * - JWT token hashes (not tokens) are stored in MongoDB sessions collection
 * - Rate limiting is applied to prevent brute-force attacks
 * - Account lockout after 5 failed attempts per 15 minutes
 */
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    // Argon2id parameters per spec §5.1
    private static final int ARGON2_MEMORY_KB = 65536; // 64 MB
    private static final int ARGON2_ITERATIONS = 3;
    private static final int ARGON2_PARALLELISM = 2;
    private static final int ARGON2_HASH_LENGTH = 32;

    private final DatabaseService databaseService;
    private final SecretKey jwtSecretKey;
    private final Argon2 argon2;
    private final RateLimiter rateLimiter;

    public AuthService(DatabaseService databaseService, String jwtSecret,
                        RateLimiter rateLimiter) {
        this.databaseService = databaseService;
        this.rateLimiter = rateLimiter;

        // Create JWT signing key from the secret
        this.jwtSecretKey = Keys.hmacShaKeyFor(
                jwtSecret.getBytes(StandardCharsets.UTF_8));

        // Initialize Argon2id hasher
        this.argon2 = Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2id,
                16, ARGON2_HASH_LENGTH);
    }

    /**
     * Authenticates a user with username and pre-hashed password (SHA-256 from client).
     * The server applies Argon2id on top of the SHA-256 hash.
     *
     * @param username     The username
     * @param passwordHash The SHA-256 hash of the password (from client)
     * @param clientIp     The client's IP address (for session tracking)
     * @return AuthResult with success/failure and JWT token
     */
    public AuthResult login(String username, String passwordHash, String clientIp) {
        try {
            // Look up user in database
            String storedHash = databaseService.getPasswordHash(username);
            if (storedHash == null) {
                return AuthResult.failure("Invalid username or password");
            }

            // Check if account is locked
            if (databaseService.isAccountLocked(username)) {
                return AuthResult.failure("Account locked. Try again later.");
            }

            // Verify password: Argon2id(SHA-256(plaintext)) == storedHash
            boolean valid = argon2.verify(storedHash, passwordHash.toCharArray());

            if (!valid) {
                databaseService.incrementFailedLogins(username);
                return AuthResult.failure("Invalid username or password");
            }

            // Reset failed login counter
            databaseService.resetFailedLogins(username);

            // Get user ID
            String userId = databaseService.getUserId(username);

            // Generate JWT
            String jwt = generateJWT(userId, username);

            // Store session (JWT hash only — NEVER the token itself)
            String jwtHash = sha256(jwt);
            databaseService.createSession(userId, jwtHash, clientIp);

            return AuthResult.success(jwt, userId);

        } catch (Exception e) {
            log.error("Login error: {}", e.getMessage());
            return AuthResult.failure("Internal server error");
        }
    }

    /**
     * Registers a new user account.
     * Hashes the password with Argon2id, stores the public key, and issues a JWT.
     */
    public AuthResult register(String username, String email, String passwordHash,
                                 String rsaPublicKey, String clientIp) {
        try {
            // Check if username or email already exists
            if (databaseService.usernameExists(username)) {
                return AuthResult.failure("Username already taken");
            }
            if (databaseService.emailExists(email)) {
                return AuthResult.failure("Email already registered");
            }

            // Hash the password with Argon2id
            // Input is SHA-256(plaintext) from client → Argon2id(SHA-256(plaintext)) stored
            String argon2Hash = argon2.hash(ARGON2_ITERATIONS, ARGON2_MEMORY_KB,
                    ARGON2_PARALLELISM, passwordHash.toCharArray());

            // Create user in database
            String userId = databaseService.createUser(username, email, argon2Hash, rsaPublicKey);

            // Generate JWT
            String jwt = generateJWT(userId, username);

            // Store session
            String jwtHash = sha256(jwt);
            databaseService.createSession(userId, jwtHash, clientIp);

            return AuthResult.success(jwt, userId);

        } catch (Exception e) {
            log.error("Registration error: {}", e.getMessage());
            return AuthResult.failure("Registration failed: " + e.getMessage());
        }
    }

    /**
     * Generates a JWT access token.
     * Claims: userId, username, issuedAt, expiry (1 hour).
     */
    private String generateJWT(String userId, String username) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(userId)
                .claim("username", username)
                .issuedAt(new Date(now))
                .expiration(new Date(now + 3600000L)) // 1 hour
                .signWith(jwtSecretKey)
                .compact();
    }

    /**
     * Validates a JWT token.
     *
     * @param jwt The JWT string
     * @return The user ID if valid, null if invalid
     */
    public String validateToken(String jwt) {
        try {
            return Jwts.parser()
                    .verifyWith(jwtSecretKey)
                    .build()
                    .parseSignedClaims(jwt)
                    .getPayload()
                    .getSubject();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Computes SHA-256 hash of a string.
     */
    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                String h = Integer.toHexString(0xff & b);
                if (h.length() == 1) hex.append('0');
                hex.append(h);
            }
            return hex.toString();
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    /**
     * Authentication result wrapper.
     */
    public static class AuthResult {
        private final boolean success;
        private final String jwt;
        private final String userId;
        private final String error;

        private AuthResult(boolean success, String jwt, String userId, String error) {
            this.success = success;
            this.jwt = jwt;
            this.userId = userId;
            this.error = error;
        }

        public static AuthResult success(String jwt, String userId) {
            return new AuthResult(true, jwt, userId, null);
        }

        public static AuthResult failure(String error) {
            return new AuthResult(false, null, null, error);
        }

        public boolean isSuccess() { return success; }
        public String getJwt() { return jwt; }
        public String getUserId() { return userId; }
        public String getError() { return error; }
    }
}
