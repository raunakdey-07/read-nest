package com.readnest.payment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A payment is only accepted when Razorpay's signature matches. */
class RazorpaySignatureTest {

    private static final String SECRET = "test_secret_123";

    @Test
    @DisplayName("TC-RZP-007 · HMAC matches a known value")
    void hmacMatchesKnownValue() {
        // reference value computed with: echo -n "order_1|pay_1" | openssl dgst -sha256 -hmac test_secret_123
        assertEquals("058bc429886f86d0634adebdf315468904fbaaab269f73f52b0bd70f5cbec063",
                RazorpaySignature.hmacHex(SECRET, "order_1|pay_1"));
    }

    @Test
    @DisplayName("TC-RZP-007 · Valid signature is accepted")
    void validSignatureIsAccepted() {
        String sig = RazorpaySignature.hmacHex(SECRET, "order_ABC|pay_XYZ");
        assertTrue(RazorpaySignature.verifyPayment("order_ABC", "pay_XYZ", sig, SECRET));
    }

    @Test
    @DisplayName("TC-RZP-007 · Tampered order or payment is rejected")
    void tamperedOrderOrPaymentIsRejected() {
        String sig = RazorpaySignature.hmacHex(SECRET, "order_ABC|pay_XYZ");
        assertFalse(RazorpaySignature.verifyPayment("order_OTHER", "pay_XYZ", sig, SECRET));
        assertFalse(RazorpaySignature.verifyPayment("order_ABC", "pay_OTHER", sig, SECRET));
        assertFalse(RazorpaySignature.verifyPayment("order_ABC", "pay_XYZ", sig, "wrong_secret"));
    }

    @Test
    @DisplayName("TC-RZP-007 · Missing values are rejected")
    void missingValuesAreRejected() {
        assertFalse(RazorpaySignature.verifyPayment(null, "p", "s", SECRET));
        assertFalse(RazorpaySignature.verifyPayment("o", "p", "s", ""));
    }

    @Test
    @DisplayName("TC-RZP-009 / TC-RZP-010 · Webhook signature covers the whole body")
    void webhookSignatureCoversTheWholeBody() {
        String body = "{\"event\":\"payment.captured\"}";
        String sig = RazorpaySignature.hmacHex("wh_secret", body);
        assertTrue(RazorpaySignature.verifyWebhook(body, sig, "wh_secret"));
        assertFalse(RazorpaySignature.verifyWebhook(body + " ", sig, "wh_secret"));
    }
}
