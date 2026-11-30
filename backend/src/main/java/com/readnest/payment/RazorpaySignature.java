package com.readnest.payment;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Razorpay signature checks (no Spring code, so it is unit-tested in RazorpaySignatureTest).
 *
 * After a payment, Razorpay gives the browser: order_id, payment_id and a signature.
 * The signature is HMAC-SHA256(order_id + "|" + payment_id) using YOUR secret key.
 * Only Razorpay and this server know the secret, so a fake "I paid" message can't produce a valid signature.
 */
public final class RazorpaySignature {

    private RazorpaySignature() {}

    public static String hmacHex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC not available", e);
        }
    }

    /** Checkout success callback: signature = HMAC(order_id|payment_id). */
    public static boolean verifyPayment(String orderId, String paymentId, String signature, String secret) {
        if (orderId == null || paymentId == null || signature == null || secret == null || secret.isBlank()) return false;
        return constantTimeEquals(hmacHex(secret, orderId + "|" + paymentId), signature);
    }

    /** Webhook: signature = HMAC(raw request body) with the webhook secret. */
    public static boolean verifyWebhook(String rawBody, String signature, String webhookSecret) {
        if (rawBody == null || signature == null || webhookSecret == null || webhookSecret.isBlank()) return false;
        return constantTimeEquals(hmacHex(webhookSecret, rawBody), signature);
    }

    /** Compare without leaking timing information. */
    static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
