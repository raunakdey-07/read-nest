package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("B4 · Payment options & online payment checks (PAY, RZP)")
class B4_PaymentTest extends ApiTestBase {

    @Test
    @DisplayName("TC-PAY-001 · Pay at the library: booking unpaid until the owner marks it")
    void payAtLibrary() {
        JsonNode b = bookAnywhere(newStudent(), "PAY_AT_LIBRARY");
        assertEquals("PAY_AT_LIBRARY", b.path("paymentMode").asText());
        assertFalse(b.path("paid").asBoolean());
    }

    @Test
    @DisplayName("TC-PAY-002 · Pay by the library's UPI QR")
    void upiQr() {
        OwnerLib ol = newApprovedLibrary("UPI Library " + RUN);   // owner uploaded a UPI QR in KYC
        JsonNode b = book(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "MORNING", "UPI_QR");
        assertEquals("UPI_QR", b.path("paymentMode").asText());
        assertEquals("testowner@okaxis", b.path("libraryUpiId").asText());
        assertFalse(b.path("paid").asBoolean());
        expectStatus(get("/api/libraries/" + ol.libraryId() + "/upi-qr", null), 200);
    }

    @Test
    @DisplayName("TC-PAY-003 · UPI QR at a library without a QR is refused")
    void upiWithoutQr() {
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();   // sample owner has no QR image
        String d = nextDate();
        expectError(tryBook(newStudent(), lib, freeSeat(lib, d, "MORNING", null), d, "MORNING", "UPI_QR"), 400,
                "doesn't accept UPI yet");
    }

    @Test
    @DisplayName("TC-PAY-004 · Pay from wallet: paid at once and balance goes down")
    void wallet() {
        Account s = newStudent();
        topUp(s, 500);
        JsonNode b = bookAnywhere(s, "WALLET");
        assertTrue(b.path("paid").asBoolean());
        int amount = b.path("amount").asInt();
        assertEquals(500 - amount + cashback(amount), walletBalance(s), "paid, plus the wallet cashback");
    }

    @Test
    @DisplayName("TC-PAY-005 · Wallet balance too low: nothing booked or charged")
    void walletTooLow() {
        Account s = newStudent();
        topUp(s, 50);
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        expectError(tryBook(s, lib, freeSeat(lib, d, "MORNING", null), d, "MORNING", "WALLET"), 400, "Not enough money in your wallet");
        assertEquals(50, walletBalance(s));
        assertEquals(0, get("/api/bookings/mine", s.token()).body().size());
    }

    @Test
    @DisplayName("TC-PAY-006 · Wallet cashback is credited")
    void cashback() {
        Res before = get("/api/admin/settings", adminToken());
        int commission = before.body().path("commissionPercent").asInt();
        int oldCashback = before.body().path("walletCashbackPercent").asInt();
        try {
            expectStatus(put("/api/admin/settings", map("commissionPercent", commission, "walletCashbackPercent", 5), adminToken()), 200);
            Account s = newStudent();
            topUp(s, 1000);
            JsonNode b = bookAnywhere(s, "WALLET");
            int amount = b.path("amount").asInt();
            assertEquals(1000 - amount + amount * 5 / 100, walletBalance(s));
        } finally {
            put("/api/admin/settings", map("commissionPercent", commission, "walletCashbackPercent", oldCashback), adminToken());
        }
    }

    @Test
    @DisplayName("TC-PAY-007 · Online payment is off without Razorpay keys")
    void onlineOff() {
        Res cfg = get("/api/payments/config", newStudent().token());
        expectStatus(cfg, 200);
        assertFalse(cfg.body().path("enabled").asBoolean());
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        expectError(tryBook(newStudent(), lib, freeSeat(lib, d, "MORNING", null), d, "MORNING", "ONLINE"), 400,
                "Online payment is not set up yet");
    }

    @Test
    @DisplayName("TC-PAY-008 · Unknown payment mode falls back to pay at the library")
    void unknownMode() {
        JsonNode b = bookAnywhere(newStudent(), "BITCOIN");
        assertEquals("PAY_AT_LIBRARY", b.path("paymentMode").asText());
    }

    @Test
    @DisplayName("TC-RZP-007 · A made-up payment confirmation is refused")
    void fakeVerify() {
        Account s = newStudent();
        Res r = post("/api/payments/verify", map("orderId", "order_FAKE123", "paymentId", "pay_FAKE", "signature", "abc"), s.token());
        assertNotEquals(200, r.status());
        assertEquals(0, walletBalance(s));
    }

    @Test
    @DisplayName("TC-RZP-009 · Webhook with a valid signature is accepted")
    void webhookValid() throws Exception {
        String body = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_T1\",\"order_id\":\"order_unknown\"}}}}";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test_webhook_secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        Res r = call("POST", "/api/payments/webhook", body, null, Map.of("X-Razorpay-Signature", sig));
        expectStatus(r, 200);
    }

    @Test
    @DisplayName("TC-RZP-010 · Webhook with a bad signature is refused")
    void webhookBad() {
        String body = "{\"event\":\"payment.captured\"}";
        Res r = call("POST", "/api/payments/webhook", body, null, Map.of("X-Razorpay-Signature", "deadbeef"));
        expectError(r, 403, "Bad webhook signature");
    }

    @Test
    @DisplayName("TC-RZP-011 · A cancelled booking cannot be paid")
    void payCancelled() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, null);
        expectStatus(post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token()), 200);
        Res r = post("/api/payments/booking/" + b.path("id").asLong(), null, s.token());
        expectStatus(r, 400);
    }

    @Test
    @DisplayName("TC-RZP-012 · An already paid booking cannot be paid again")
    void payPaid() {
        Account s = newStudent();
        topUp(s, 500);
        JsonNode b = bookAnywhere(s, "WALLET");
        expectError(post("/api/payments/booking/" + b.path("id").asLong(), null, s.token()), 400, "already paid");
    }

    @Test
    @DisplayName("TC-RZP-013 · Pay online for a pay-at-desk booking is refused")
    void payNotOnline() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, "PAY_AT_LIBRARY");
        expectError(post("/api/payments/booking/" + b.path("id").asLong(), null, s.token()), 400, "not set to online payment");
    }

    @Test
    @DisplayName("TC-RZP-015 · Cannot pay (or see) another student's booking")
    void payOthers() {
        JsonNode b = bookAnywhere(newStudent(), null);
        expectStatus(post("/api/payments/booking/" + b.path("id").asLong(), null, newStudent().token()), 404);
    }
}
