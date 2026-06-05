package com.securechat.server;

import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class PasswordHashTest {

    @Test
    public void testArgon2HashingAndVerification() {
        Argon2 argon2 = Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2id, 16, 32);
        String password = "superSecretPasswordHashFromClient";

        // 1. Hash the password
        String hash = argon2.hash(3, 65536, 2, password.toCharArray());
        assertNotNull(hash);
        assertTrue(hash.startsWith("$argon2id$"));

        // 2. Verify with correct password
        assertTrue(argon2.verify(hash, password.toCharArray()));

        // 3. Verify with wrong password
        assertFalse(argon2.verify(hash, "wrongPassword".toCharArray()));
    }
}
