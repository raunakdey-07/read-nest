package com.readnest.auth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class OtpCodesTest {

    @Test
    @DisplayName("TC-OTP-012 · Codes are 6 digits")
    void codesAreSixDigits() {
        for (int i = 0; i < 200; i++) assertTrue(OtpCodes.newCode().matches("\\d{6}"));
    }

    @Test
    @DisplayName("TC-OTP-001 · Codes are random")
    void codesAreRandom() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) seen.add(OtpCodes.newCode());
        assertTrue(seen.size() > 190, "codes should almost never repeat");
    }

    @Test
    @DisplayName("TC-OTP-005 · Only the right code matches")
    void onlyTheRightCodeMatches() {
        String salt = OtpCodes.newSalt();
        String hash = OtpCodes.hash("123456", salt);
        assertTrue(OtpCodes.matches("123456", salt, hash));
        assertFalse(OtpCodes.matches("123457", salt, hash));
        assertFalse(OtpCodes.matches("12345", salt, hash));
        assertFalse(OtpCodes.matches(null, salt, hash));
    }

    @Test
    @DisplayName("TC-SEC-017 · Stored hash never contains the code")
    void hashNeverContainsTheCodeAndDependsOnSalt() {
        String h1 = OtpCodes.hash("123456", "a");
        String h2 = OtpCodes.hash("123456", "b");
        assertNotEquals(h1, h2);
        assertFalse(h1.contains("123456"));
    }
}
