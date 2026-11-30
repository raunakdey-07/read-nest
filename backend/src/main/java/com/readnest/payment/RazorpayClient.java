package com.readnest.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.readnest.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

/**
 * Talks to Razorpay's REST API with Java's built-in HttpClient (no extra library needed).
 * Keys come from application.properties / environment variables:
 *   RAZORPAY_KEY_ID      e.g. rzp_test_xxxxx  (test keys move no real money)
 *   RAZORPAY_KEY_SECRET
 * If the keys are empty, online payment is simply switched off and the app keeps working.
 */
@Component
public class RazorpayClient {

    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public RazorpayClient(@Value("${app.razorpay.key-id:}") String keyId,
                          @Value("${app.razorpay.key-secret:}") String keySecret,
                          @Value("${app.razorpay.webhook-secret:}") String webhookSecret,
                          ObjectMapper json) {
        this.keyId = keyId.trim();
        this.keySecret = keySecret.trim();
        this.webhookSecret = webhookSecret.trim();
        this.json = json;
    }

    public boolean enabled() {
        return !keyId.isEmpty() && !keySecret.isEmpty();
    }

    public boolean testMode() {
        return keyId.startsWith("rzp_test_");
    }

    public String keyId() {
        return keyId;
    }

    public boolean verifyPayment(String orderId, String paymentId, String signature) {
        return RazorpaySignature.verifyPayment(orderId, paymentId, signature, keySecret);
    }

    public boolean verifyWebhook(String body, String signature) {
        return RazorpaySignature.verifyWebhook(body, signature, webhookSecret);
    }

    /** POST /v1/orders. Amount is in paise (₹1 = 100). Returns Razorpay's order id ("order_…"). */
    public String createOrder(int amountPaise, String receipt, Map<String, String> notes) {
        if (!enabled()) throw ApiException.badRequest("Online payment is not set up yet.");
        try {
            String body = json.writeValueAsString(Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt, "notes", notes));
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.razorpay.com/v1/orders"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Basic " + Base64.getEncoder()
                            .encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8)))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            JsonNode node = json.readTree(res.body());
            if (res.statusCode() / 100 != 2 || !node.hasNonNull("id")) {
                String why = node.path("error").path("description").asText("unknown error");
                throw ApiException.badRequest("Razorpay refused the payment: " + why);
            }
            return node.get("id").asText();
        } catch (ApiException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ApiException.badRequest("Could not reach Razorpay. Try again.");
        } catch (Exception e) {
            throw ApiException.badRequest("Could not reach Razorpay. Check your internet and keys.");
        }
    }
}
