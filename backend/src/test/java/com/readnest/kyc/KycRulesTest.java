package com.readnest.kyc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KycRulesTest {

    @Test
    @DisplayName("TC-KYC-003 / TC-KYC-012 · Aadhaar must be 12 digits and is masked")
    void aadhaarMustBeTwelveDigitsAndIsMasked() {
        assertTrue(KycRules.validAadhaar("123412341234"));
        assertFalse(KycRules.validAadhaar("12341234123"));
        assertFalse(KycRules.validAadhaar("1234 1234 1234"));
        assertEquals("XXXX XXXX 1234", KycRules.maskAadhaar("999988881234"));
    }

    @Test
    @DisplayName("TC-KYC-005 · PAN format")
    void panFormat() {
        assertTrue(KycRules.validPan("ABCDE1234F"));
        assertFalse(KycRules.validPan("abcde1234f"));
        assertFalse(KycRules.validPan("ABCD12345F"));
    }

    @Test
    @DisplayName("TC-KYC-006 · UPI ID format")
    void upiFormat() {
        assertTrue(KycRules.validUpi("library.desk@okaxis"));
        assertFalse(KycRules.validUpi("no-at-sign"));
        assertFalse(KycRules.validUpi("x@1"));
    }
}
