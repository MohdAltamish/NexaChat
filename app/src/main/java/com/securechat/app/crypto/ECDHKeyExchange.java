package com.securechat.app.crypto;

/**
 * Placeholder for ECDH (Elliptic Curve Diffie-Hellman) key exchange using X25519.
 *
 * WHY ECDH / X25519:
 * - Provides forward secrecy: even if long-term RSA keys are compromised,
 *   past session keys cannot be recovered.
 * - X25519 is significantly faster than RSA for key exchange.
 * - This will replace RSA key exchange in Phase 4.
 *
 * TODO: Implement X25519 key agreement protocol
 * TODO: Implement Double Ratchet session key rotation
 * TODO: Integrate with the messaging pipeline to replace RSA-based key exchange
 */
public final class ECDHKeyExchange {

    private ECDHKeyExchange() {
        // Prevent instantiation
    }

    // TODO Phase 4: Generate X25519 ephemeral keypair
    // TODO Phase 4: Perform ECDH key agreement to derive shared secret
    // TODO Phase 4: Use HKDF to derive AES session key from shared secret
    // TODO Phase 4: Implement ratchet key rotation for forward secrecy
}
