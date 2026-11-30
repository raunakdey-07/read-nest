package com.readnest.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.readnest.common.AuthUser;
import com.readnest.payment.PaymentService.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * GET  /api/payments/config                 is online payment switched on?
 * POST /api/payments/booking/{id}           start paying for a booking   (student)
 * POST /api/payments/wallet {amount}        start a wallet top-up        (student)
 * POST /api/payments/verify                 send back Razorpay's signature (student)
 * POST /api/payments/webhook                Razorpay -> server (public, signature-checked)
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService service;
    private final ObjectMapper json;

    public PaymentController(PaymentService service, ObjectMapper json) {
        this.service = service;
        this.json = json;
    }

    @GetMapping("/config")
    public ConfigView config() {
        return service.config();
    }

    @PostMapping("/booking/{id}")
    public CheckoutView booking(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.forBooking(me, id);
    }

    @PostMapping("/wallet")
    public CheckoutView wallet(@AuthenticationPrincipal AuthUser me, @RequestBody Map<String, Integer> body) {
        Integer amount = body.get("amount");
        return service.forWallet(me, amount == null ? 0 : amount);
    }

    @PostMapping("/verify")
    public VerifyResult verify(@AuthenticationPrincipal AuthUser me, @RequestBody VerifyRequest r) {
        return service.verify(me, r);
    }

    @PostMapping("/webhook")
    public Map<String, Object> webhook(@RequestBody String raw, @RequestHeader(value = "X-Razorpay-Signature", required = false) String sig) throws Exception {
        JsonNode payment = json.readTree(raw).path("payload").path("payment").path("entity");
        service.webhook(raw, sig, payment.path("order_id").asText(null), payment.path("id").asText(null));
        return Map.of("ok", true);
    }
}
