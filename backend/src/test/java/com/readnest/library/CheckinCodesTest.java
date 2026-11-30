package com.readnest.library;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CheckinCodesTest {

    @Test
    @DisplayName("TC-DQR-001 · Desk codes are 6 clear characters")
    void newCodesAreSixUnambiguousCharacters() {
        for (int i = 0; i < 100; i++) {
            String c = CheckinCodes.newCode();
            assertTrue(c.matches("[A-HJ-NP-Z2-9]{6}"), c);
        }
    }

    @Test
    @DisplayName("TC-CHK-002 · Scanned QR and typed code both work")
    void scannedQrAndTypedCodeBothWork() {
        assertTrue(CheckinCodes.matches("READNEST-CHECKIN:12:K7P2QX", 12, "K7P2QX"));
        assertTrue(CheckinCodes.matches(" k7p2qx ", 12, "K7P2QX"));
    }

    @Test
    @DisplayName("TC-CHK-013 · Another library's poster is rejected")
    void anotherLibrarysPosterIsRejected() {
        assertFalse(CheckinCodes.matches("READNEST-CHECKIN:99:K7P2QX", 12, "K7P2QX"));
    }

    @Test
    @DisplayName("TC-CHK-006 · Wrong or empty desk code is rejected")
    void wrongOrEmptyCodeIsRejected() {
        assertFalse(CheckinCodes.matches("AAAAAA", 12, "K7P2QX"));
        assertFalse(CheckinCodes.matches("", 12, "K7P2QX"));
        assertFalse(CheckinCodes.matches(null, 12, "K7P2QX"));
        assertFalse(CheckinCodes.matches("K7P2QX", 12, null));
    }
}
