package com.readnest.wallet;

import com.readnest.common.AuthUser;
import com.readnest.wallet.WalletService.WalletView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** GET /api/consumer/wallet, POST /api/consumer/wallet/topup {amount} */
@RestController
@RequestMapping("/api/consumer/wallet")
public class WalletController {

    private final WalletService wallet;
    private final com.readnest.payment.RazorpayClient razorpay;

    public WalletController(WalletService wallet, com.readnest.payment.RazorpayClient razorpay) {
        this.wallet = wallet;
        this.razorpay = razorpay;
    }

    @GetMapping
    public WalletView view(@AuthenticationPrincipal AuthUser me) {
        return wallet.view(me.id());
    }

    @PostMapping("/topup")
    public WalletView topUp(@AuthenticationPrincipal AuthUser me, @RequestBody Map<String, Integer> body) {
        // free "test" top-ups only while Razorpay keys are not set; with keys, money must come through Razorpay
        if (razorpay.enabled()) throw com.readnest.common.ApiException.badRequest("Use Razorpay to add money.");
        Integer amount = body.get("amount");
        return wallet.topUp(me.id(), amount == null ? 0 : amount);
    }
}
