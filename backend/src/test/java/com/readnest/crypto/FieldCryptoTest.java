package com.readnest.crypto;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Encryption of KYC fields (the PAN number) in the database. */
@DisplayName("KYC field encryption (SCL)")
class FieldCryptoTest {

    @AfterEach
    void backToDevKey() {
        FieldCrypto.useKey(FieldCrypto.DEV_KEY);
    }

    @Test
    @DisplayName("TC-SCL-012 · A PAN is stored as enc:v1:... and comes back unchanged")
    void roundTrip() {
        String stored = FieldCrypto.encrypt("ABCDE1234F");
        assertTrue(stored.startsWith(FieldCrypto.PREFIX));
        assertTrue(!stored.contains("ABCDE"));
        assertEquals("ABCDE1234F", FieldCrypto.decrypt(stored));
        assertTrue(stored.length() < 100, "fits the 255-character column");
    }

    @Test
    @DisplayName("TC-SCL-013 · The same PAN encrypts differently every time (random nonce)")
    void randomNonce() {
        assertNotEquals(FieldCrypto.encrypt("ABCDE1234F"), FieldCrypto.encrypt("ABCDE1234F"));
    }

    @Test
    @DisplayName("TC-SCL-014 · Older plain values and empty values are read as they are")
    void plainPassThrough() {
        assertEquals("ABCDE1234F", FieldCrypto.decrypt("ABCDE1234F"));
        assertNull(FieldCrypto.encrypt(null));
        assertEquals("", FieldCrypto.encrypt(""));
        String once = FieldCrypto.encrypt("ABCDE1234F");
        assertEquals(once, FieldCrypto.encrypt(once), "never encrypted twice");
    }

    @Test
    @DisplayName("TC-SCL-015 · A different key cannot read the value; a wrong-size key is refused")
    void wrongKey() {
        String stored = FieldCrypto.encrypt("ABCDE1234F");
        FieldCrypto.useKey(Base64.getEncoder().encodeToString("another-32-byte-key-for-testing!".getBytes()));
        assertThrows(IllegalStateException.class, () -> FieldCrypto.decrypt(stored));
        assertThrows(IllegalStateException.class, () -> FieldCrypto.useKey(Base64.getEncoder().encodeToString("short".getBytes())));
    }

    @Test
    @DisplayName("TC-SCL-016 · A real server refuses to start with the development key")
    void prodNeedsKey() {
        assertThrows(IllegalStateException.class, () -> new CryptoConfig("", "prod"));
        assertThrows(IllegalStateException.class, () -> new CryptoConfig(FieldCrypto.DEV_KEY, "prod"));
        new CryptoConfig(Base64.getEncoder().encodeToString("prod-key-0123456789-abcdefghijkl".getBytes()), "prod");
        new CryptoConfig("", "dev");
    }
}
