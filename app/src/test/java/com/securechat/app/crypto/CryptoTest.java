package com.securechat.app.crypto;

import static org.junit.Assert.*;
import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.Base64;
import com.google.gson.JsonObject;
import com.securechat.app.network.MessageProtocol;

public class CryptoTest {

    @Test
    public void testAESCipherEncryptDecrypt() {
        byte[] aesKey = AESCipher.generateKey();
        String plaintextString = "Hello, SecureChat! This is an E2E encrypted message.";
        byte[] plaintext = plaintextString.getBytes(StandardCharsets.UTF_8);

        // 1. Encrypt
        AESCipher.EncryptionResult result = AESCipher.encrypt(plaintext, aesKey, null);
        assertNotNull(result);
        assertNotNull(result.getIv());
        assertNotNull(result.getCiphertext());
        assertEquals(CryptoConstants.GCM_IV_SIZE_BYTES, result.getIv().length);

        // 2. Decrypt
        byte[] decryptedBytes = AESCipher.decrypt(result.getIv(), result.getCiphertext(), aesKey, null);
        String decryptedString = new String(decryptedBytes, StandardCharsets.UTF_8);
        assertEquals(plaintextString, decryptedString);
    }

    @Test
    public void testAESCipherDifferentIV() {
        byte[] aesKey = AESCipher.generateKey();
        byte[] plaintext = "Deduplication and unique IV testing".getBytes(StandardCharsets.UTF_8);

        Set<String> ivs = new HashSet<>();
        int runs = 1000; // Using 1000 to keep unit tests fast while ensuring high randomness
        for (int i = 0; i < runs; i++) {
            AESCipher.EncryptionResult result = AESCipher.encrypt(plaintext, aesKey, null);
            String ivBase64 = Base64.getEncoder().encodeToString(result.getIv());
            assertFalse("IV reused in run " + i, ivs.contains(ivBase64));
            ivs.add(ivBase64);
        }
    }

    @Test
    public void testMessageProtocolSerialization() {
        String toUserId = "recipient123";
        String iv = "someRandomIVBase64";
        String ciphertext = "someEncryptedCiphertextBase64";
        String encryptedAESKey = "someRSAEncryptedAESKeyBase64";
        String messageType = "text";
        String jwt = "dummyJwtToken";

        // 1. Serialize
        String jsonMsg = MessageProtocol.createSendMessage(
                toUserId, iv, ciphertext, encryptedAESKey, messageType, null, jwt
        );

        assertNotNull(jsonMsg);
        assertTrue(jsonMsg.endsWith("\n"));

        // 2. Deserialize
        JsonObject envelope = MessageProtocol.parseMessage(jsonMsg);
        assertNotNull(envelope);
        assertEquals(MessageProtocol.MSG_SEND, MessageProtocol.getType(envelope));
        assertEquals(jwt, envelope.get("authorization").getAsString());

        JsonObject payload = MessageProtocol.getPayload(envelope);
        assertNotNull(payload);
        assertEquals(toUserId, payload.get("to").getAsString());
        assertEquals(iv, payload.get("iv").getAsString());
        assertEquals(ciphertext, payload.get("ciphertext").getAsString());
        assertEquals(encryptedAESKey, payload.get("encryptedAESKey").getAsString());
        assertEquals(messageType, payload.get("messageType").getAsString());
    }
}
